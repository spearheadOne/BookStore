package org.abondar.experimental.bookstore.search.admin;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.route.SearchApiConfiguration;
import org.abondar.experimental.bookstore.search.route.SearchHttp;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IndexAdminRoutes extends RouteBuilder {
  private final IndexAdminService indexAdminService;
  private final SearchHttp http;

  @Override
  public void configure() {
    from("direct:createIndexes")
        .routeId("create-search-indexes")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .bean(indexAdminService, "createIndexes")
        .process(exchange -> http.respond(exchange, 201, null));
    from("direct:deleteIndexes")
        .routeId("delete-search-indexes")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .bean(indexAdminService, "deleteIndexes")
        .process(exchange -> http.respond(exchange, 204, null));
  }
}
