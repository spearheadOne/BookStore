package org.abondar.experimental.bookstore.search.adapter.in.rest;

import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.abondar.experimental.bookstore.search.book.application.port.in.SearchBookContentUseCase;
import org.abondar.experimental.bookstore.search.book.application.port.in.SearchBookMetadataUseCase;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.SearchCatalogUseCase;
import org.abondar.experimental.bookstore.search.config.SecurityConfig;
import org.abondar.experimental.bookstore.search.index.application.port.in.CreateIndexUseCase;
import org.abondar.experimental.bookstore.search.index.application.port.in.DeleteIndexUseCase;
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
  @MockitoBean protected SearchBookMetadataUseCase metadataUseCase;
  @MockitoBean protected SearchBookContentUseCase contentUseCase;
  @MockitoBean protected SearchCatalogUseCase catalogUseCase;
  @MockitoBean protected CreateIndexUseCase createIndexUseCase;
  @MockitoBean protected DeleteIndexUseCase deleteIndexUseCase;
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
  @Import({SecurityConfig.class, SearchRestRoutes.class})
  static class WebConfig {}
}
