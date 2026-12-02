package org.abondar.experimental.bookstore.search.route;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.api.model.BookContentFormat;
import org.abondar.experimental.bookstore.search.api.model.BookSearchResult;
import org.abondar.experimental.bookstore.search.api.model.CatalogSearchResult;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.book.query.BookSearchContentQuery;
import org.abondar.experimental.bookstore.search.book.query.BookSearchMetadataQuery;
import org.abondar.experimental.bookstore.search.catalog.CatalogDocument;
import org.abondar.experimental.bookstore.search.catalog.CatalogSearchQuery;
import org.apache.camel.Body;
import org.apache.camel.Exchange;
import org.apache.camel.component.platform.http.springboot.PlatformHttpMessage;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class SearchHttp {
  private static final String HEAD_REQUEST = "searchHeadRequest";
  private final JsonMapper jsonMapper;

  public void readMetadataQuery(Exchange exchange) {
    var request = request(exchange);
    exchange
        .getMessage()
        .setBody(
            new BookSearchMetadataQuery(
                uuid(request.getParameter("bookId")),
                text(request.getParameter("isbn")),
                uuid(request.getParameter("catalogId")),
                text(request.getParameter("q")),
                limit(request)));
  }

  public void readContentQuery(Exchange exchange) {
    var request = request(exchange);
    var format = request.getParameter("format");
    exchange
        .getMessage()
        .setBody(
            new BookSearchContentQuery(
                uuid(request.getParameter("bookId")),
                format == null ? null : BookContentFormat.fromValue(format).getValue(),
                text(request.getParameter("originalFilename")),
                text(request.getParameter("q")),
                limit(request)));
  }

  public void readCatalogQuery(Exchange exchange) {
    var request = request(exchange);
    exchange
        .getMessage()
        .setBody(
            new CatalogSearchQuery(
                uuid(request.getParameter("id")),
                text(request.getParameter("name")),
                limit(request)));
  }

  public void bookResults(Exchange exchange, @Body List<BookMetadataDocument> documents) {
    respond(exchange, 200, documents.stream().map(SearchHttp::bookResult).toList());
  }

  public void catalogResults(Exchange exchange, @Body List<CatalogDocument> documents) {
    var results =
        documents.stream()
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
    var request = ((PlatformHttpMessage) exchange.getMessage()).getRequest();
    exchange.setProperty(HEAD_REQUEST, "HEAD".equals(request.getMethod()));
    return request;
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

  public void respond(Exchange exchange, int status, Object body) {
    var message = exchange.getMessage();
    message.removeHeaders("*");
    message.setHeader(Exchange.HTTP_RESPONSE_CODE, status);
    if (body == null) {
      message.setBody(null);
      return;
    }

    message.setHeader(Exchange.CONTENT_TYPE, "application/json");
    byte[] json = jsonMapper.writeValueAsBytes(body);
    if (Boolean.TRUE.equals(exchange.getProperty(HEAD_REQUEST, Boolean.class))) {
      message.setHeader(Exchange.CONTENT_LENGTH, json.length);
      message.setBody(null);
    } else {
      message.setBody(json);
    }
  }
}
