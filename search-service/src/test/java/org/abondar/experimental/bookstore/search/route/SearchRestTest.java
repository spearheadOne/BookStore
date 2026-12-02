package org.abondar.experimental.bookstore.search.route;

import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.abondar.experimental.bookstore.search.admin.AdminRoutes;
import org.abondar.experimental.bookstore.search.admin.AdminService;
import org.abondar.experimental.bookstore.search.book.route.BookRestRoutes;
import org.abondar.experimental.bookstore.search.book.service.BookSearchService;
import org.abondar.experimental.bookstore.search.catalog.route.CatalogRestRoutes;
import org.abondar.experimental.bookstore.search.catalog.service.CatalogSearchService;
import org.abondar.experimental.bookstore.search.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(
    classes = SearchRestTest.WebConfig.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class SearchRestTest {
  @LocalServerPort private int port;
  @MockitoBean private JwtDecoder jwtDecoder;
  @MockitoBean protected BookSearchService books;
  @MockitoBean protected CatalogSearchService catalogs;
  @MockitoBean protected AdminService indexes;
  protected RestTestClient client;

  @BeforeEach
  void setUpClient() {
    when(jwtDecoder.decode("test-token"))
        .thenReturn(
            Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("search-test")
                .claim(
                    "resource_access",
                    Map.of("book-search", Map.of("roles", List.of("search-admin"))))
                .build());
    when(jwtDecoder.decode("reader-token"))
        .thenReturn(
            Jwt.withTokenValue("reader-token").header("alg", "RS256").subject("reader").build());
    client =
        RestTestClient.bindToServer()
            .baseUrl("http://localhost:" + port)
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-token")
            .build();
  }

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  @Import({
    SecurityConfig.class,
    SearchApiConfiguration.class,
    SearchHttp.class,
    BookRestRoutes.class,
    CatalogRestRoutes.class,
    AdminRoutes.class
  })
  static class WebConfig {}
}
