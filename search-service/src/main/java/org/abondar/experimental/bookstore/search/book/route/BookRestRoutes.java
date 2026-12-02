package org.abondar.experimental.bookstore.search.book.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.service.BookSearchService;
import org.abondar.experimental.bookstore.search.route.SearchApiConfiguration;
import org.abondar.experimental.bookstore.search.route.SearchHttp;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookRestRoutes extends RouteBuilder {
  private final BookSearchService bookSearchService;
  private final SearchHttp http;

  @Override
  public void configure() {
    // HEAD uses the same lookup as GET and the HTTP helper omits the body.
    from("platform-http:/api/v1/search/books?httpMethodRestrict=HEAD")
        .routeId("head-search-book-metadata")
        .to("direct:searchBookMetadata");
    from("platform-http:/api/v1/search/books/content?httpMethodRestrict=HEAD")
        .routeId("head-search-book-content")
        .to("direct:searchBookContent");
    from("direct:searchBookMetadata")
        .routeId("search-book-metadata")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .process(http::readMetadataQuery)
        .bean(bookSearchService, "searchBookMetadata")
        .bean(http, "bookResults");
    from("direct:searchBookContent")
        .routeId("search-book-content")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .process(http::readContentQuery)
        .bean(bookSearchService, "searchBookContent")
        .bean(http, "bookResults");
  }
}
