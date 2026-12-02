package org.abondar.experimental.bookstore.search.adapter.in.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.adapter.in.generated.searchservice.model.BookContentFormat;
import org.abondar.experimental.bookstore.adapter.in.generated.searchservice.model.BookSearchResult;
import org.abondar.experimental.bookstore.adapter.in.generated.searchservice.model.CatalogSearchResult;
import org.abondar.experimental.bookstore.search.book.application.exception.BookSearchException;
import org.abondar.experimental.bookstore.search.book.application.port.in.BookSearchContentQuery;
import org.abondar.experimental.bookstore.search.book.application.port.in.BookSearchMetadataQuery;
import org.abondar.experimental.bookstore.search.book.application.port.in.SearchBookContentUseCase;
import org.abondar.experimental.bookstore.search.book.application.port.in.SearchBookMetadataUseCase;
import org.abondar.experimental.bookstore.search.book.domain.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.catalog.application.exception.CatalogSearchException;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.CatalogSearchQuery;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.SearchCatalogUseCase;
import org.abondar.experimental.bookstore.search.index.application.exception.IndexCreationFailedException;
import org.abondar.experimental.bookstore.search.index.application.exception.IndexDeletionFailedException;
import org.abondar.experimental.bookstore.search.index.application.port.in.CreateIndexUseCase;
import org.abondar.experimental.bookstore.search.index.application.port.in.DeleteIndexUseCase;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.platform.http.springboot.PlatformHttpMessage;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class SearchRestRoutes extends RouteBuilder {
  private final SearchBookMetadataUseCase metadataSearch;
  private final SearchBookContentUseCase contentSearch;
  private final SearchCatalogUseCase catalogSearch;
  private final CreateIndexUseCase createIndexes;
  private final DeleteIndexUseCase deleteIndexes;
  private final JsonMapper jsonMapper;

  @Override
  public void configure() {
    onException(IllegalArgumentException.class)
        .handled(true)
        .process(exchange -> respond(exchange, 400, null));
    onException(
            BookSearchException.class,
            CatalogSearchException.class,
            IndexCreationFailedException.class,
            IndexDeletionFailedException.class)
        .handled(true)
        .log(LoggingLevel.ERROR, "Search operation failed: ${exception.stacktrace}")
        .process(exchange -> respond(exchange, 503, null));

    rest().openApi("static/openapi.yaml");

    // Preserve the implicit HEAD support previously provided by Spring MVC for GET endpoints.
    from("platform-http:/api/v1/search/books?httpMethodRestrict=HEAD")
        .routeId("head-search-book-metadata")
        .to("direct:searchBookMetadata");
    from("platform-http:/api/v1/search/books/content?httpMethodRestrict=HEAD")
        .routeId("head-search-book-content")
        .to("direct:searchBookContent");
    from("platform-http:/api/v1/search/catalogs?httpMethodRestrict=HEAD")
        .routeId("head-search-catalogs")
        .to("direct:searchCatalogs");

    from("direct:searchBookMetadata").routeId("search-book-metadata").process(this::searchMetadata);
    from("direct:searchBookContent").routeId("search-book-content").process(this::searchContent);
    from("direct:searchCatalogs").routeId("search-catalogs").process(this::searchCatalogs);
    from("direct:createIndexes")
        .routeId("create-search-indexes")
        .process(
            exchange -> {
              createIndexes.createIndexes();
              respond(exchange, 201, null);
            });
    from("direct:deleteIndexes")
        .routeId("delete-search-indexes")
        .process(
            exchange -> {
              deleteIndexes.deleteIndexes();
              respond(exchange, 204, null);
            });
  }

  private void searchMetadata(Exchange exchange) {
    var request = request(exchange);
    var query =
        new BookSearchMetadataQuery(
            uuid(request.getParameter("bookId")),
            text(request.getParameter("isbn")),
            uuid(request.getParameter("catalogId")),
            text(request.getParameter("q")),
            limit(request));
    var results =
        metadataSearch.searchBookMetadata(query).stream()
            .map(SearchRestRoutes::bookResult)
            .toList();
    respond(exchange, 200, results);
  }

  private void searchContent(Exchange exchange) {
    var request = request(exchange);
    var format = request.getParameter("format");
    var query =
        new BookSearchContentQuery(
            uuid(request.getParameter("bookId")),
            format == null ? null : BookContentFormat.fromValue(format).getValue(),
            text(request.getParameter("originalFilename")),
            text(request.getParameter("q")),
            limit(request));
    var results =
        contentSearch.searchBookContent(query).stream().map(SearchRestRoutes::bookResult).toList();
    respond(exchange, 200, results);
  }

  private void searchCatalogs(Exchange exchange) {
    var request = request(exchange);
    var query =
        new CatalogSearchQuery(
            uuid(request.getParameter("id")), text(request.getParameter("name")), limit(request));
    var results =
        catalogSearch.searchCatalogs(query).stream()
            .map(
                document ->
                    new CatalogSearchResult(UUID.fromString(document.catalogId()), document.name()))
            .toList();
    respond(exchange, 200, results);
  }

  private static BookSearchResult bookResult(BookMetadataDocument document) {
    var result =
        new BookSearchResult(UUID.fromString(document.bookId()), document.isbn(), document.title());
    result.setDescription(document.description());
    if (document.catalogId() != null) {
      result.setCatalogId(UUID.fromString(document.catalogId()));
    }
    return result;
  }

  private static HttpServletRequest request(Exchange exchange) {
    // Read the servlet parameters so HTTP headers with the same names cannot affect a search.
    return ((PlatformHttpMessage) exchange.getMessage()).getRequest();
  }

  private static String uuid(String value) {
    return value == null || value.isBlank() ? null : UUID.fromString(value.trim()).toString();
  }

  private static String text(String value) {
    if (value != null && value.isBlank()) {
      throw new IllegalArgumentException("Search values must not be blank");
    }
    return value;
  }

  private static int limit(HttpServletRequest request) {
    var value = request.getParameter("limit");
    int limit = value == null || value.isEmpty() ? 20 : Integer.parseInt(value.strip());
    if (limit < 1 || limit > 100) {
      throw new IllegalArgumentException("Search limit must be between 1 and 100");
    }
    return limit;
  }

  private void respond(Exchange exchange, int status, Object body) {
    var message = exchange.getMessage();
    message.removeHeaders("*");
    message.setHeader(Exchange.HTTP_RESPONSE_CODE, status);
    if (body != null) {
      message.setHeader(Exchange.CONTENT_TYPE, "application/json");
    }
    if (body == null) {
      message.setBody(null);
    } else {
      byte[] json = jsonMapper.writeValueAsBytes(body);
      if ("HEAD".equals(request(exchange).getMethod())) {
        message.setHeader(Exchange.CONTENT_LENGTH, json.length);
        message.setBody(null);
      } else {
        message.setBody(json);
      }
    }
  }
}
