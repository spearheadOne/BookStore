package org.abondar.experimental.bookstore.search.admin;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.route.SearchApiConfiguration;
import org.abondar.experimental.bookstore.search.route.SearchHttp;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AdminRoutes extends RouteBuilder {
  private final AdminService adminService;
  private final SearchHttp http;

  @Override
  public void configure() {
    from("direct:createIndexes")
        .routeId("create-search-indexes")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .bean(adminService, "createIndexes")
        .process(exchange -> http.respond(exchange, 201, null));
    from("direct:deleteIndexes")
        .routeId("delete-search-indexes")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .bean(adminService, "deleteIndexes")
        .process(exchange -> http.respond(exchange, 204, null));
  }
}
