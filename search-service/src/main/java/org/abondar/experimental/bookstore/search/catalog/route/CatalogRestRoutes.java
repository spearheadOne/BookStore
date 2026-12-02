package org.abondar.experimental.bookstore.search.catalog.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.catalog.service.CatalogSearchService;
import org.abondar.experimental.bookstore.search.route.SearchApiConfiguration;
import org.abondar.experimental.bookstore.search.route.SearchHttp;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CatalogRestRoutes extends RouteBuilder {
  private final CatalogSearchService catalogSearchService;
  private final SearchHttp http;

  @Override
  public void configure() {
    from("platform-http:/api/v1/search/catalogs?httpMethodRestrict=HEAD")
        .routeId("head-search-catalogs")
        .to("direct:searchCatalogs");

    from("direct:searchCatalogs")
        .routeId("search-catalogs")
        .routeConfigurationId(SearchApiConfiguration.HTTP_ERRORS)
        .process(http::readCatalogQuery)
        .bean(catalogSearchService, "searchCatalogs")
        .bean(http, "catalogResults");
  }
}
