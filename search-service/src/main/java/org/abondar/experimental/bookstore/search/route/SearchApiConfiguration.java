package org.abondar.experimental.bookstore.search.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.admin.exception.IndexCreationFailedException;
import org.abondar.experimental.bookstore.search.admin.exception.IndexDeletionFailedException;
import org.abondar.experimental.bookstore.search.book.exception.BookSearchException;
import org.abondar.experimental.bookstore.search.catalog.exception.CatalogSearchException;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteConfigurationBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SearchApiConfiguration extends RouteConfigurationBuilder {
  public static final String HTTP_ERRORS = "search-http-errors";

  private final SearchHttp http;

  @Override
  public void configuration() {
    var errors = routeConfiguration(HTTP_ERRORS);
    errors
        .onException(IllegalArgumentException.class)
        .handled(true)
        .process(exchange -> http.respond(exchange, 400, null));
    errors
        .onException(
            BookSearchException.class,
            CatalogSearchException.class,
            IndexCreationFailedException.class,
            IndexDeletionFailedException.class)
        .handled(true)
        .log(LoggingLevel.ERROR, "Search operation failed: ${exception.stacktrace}")
        .process(exchange -> http.respond(exchange, 503, null));
  }

  @Override
  public void configure() {
    rest().openApi("static/openapi.yaml");
  }
}
