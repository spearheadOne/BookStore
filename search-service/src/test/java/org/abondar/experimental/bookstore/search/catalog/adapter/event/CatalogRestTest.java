package org.abondar.experimental.bookstore.search.catalog.adapter.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.abondar.experimental.bookstore.adapter.in.generated.searchservice.model.CatalogSearchResult;
import org.abondar.experimental.bookstore.search.adapter.in.rest.SearchRestTest;
import org.abondar.experimental.bookstore.search.catalog.application.domain.CatalogDocument;
import org.abondar.experimental.bookstore.search.catalog.application.exception.CatalogSearchException;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.CatalogSearchQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CatalogRestTest extends SearchRestTest {

  @Test
  void mapsSearchCriteriaAndResults() {
    var id = UUID.randomUUID();
    var query = new CatalogSearchQuery(id.toString(), "Science", 5);
    when(catalogUseCase.searchCatalogs(query))
        .thenReturn(List.of(new CatalogDocument(id.toString(), "Science Fiction")));

    var response =
        client
            .get()
            .uri("/api/v1/search/catalogs?id=" + id + "&name=Science&limit=5")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(CatalogSearchResult[].class)
            .returnResult()
            .getResponseBody();

    assertNotNull(response);
    assertEquals(1, response.length);
    assertEquals(id, response[0].getCatalogId());
    assertEquals("Science Fiction", response[0].getName());
    verify(catalogUseCase).searchCatalogs(query);
  }

  @Test
  void nameOnlySearchUsesTheDefaultLimit() {
    var query = new CatalogSearchQuery(null, "Science", 20);
    when(catalogUseCase.searchCatalogs(query)).thenReturn(List.of());

    client
        .get()
        .uri("/api/v1/search/catalogs?name=Science")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody()
        .json("[]");
    verify(catalogUseCase).searchCatalogs(query);
  }

  @Test
  void noCriteriaReturnsAnEmptyArrayWhenNothingIsIndexed() {
    var query = new CatalogSearchQuery(null, null, 20);
    when(catalogUseCase.searchCatalogs(query)).thenReturn(List.of());

    client
        .get()
        .uri("/api/v1/search/catalogs")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody()
        .json("[]");
    verify(catalogUseCase).searchCatalogs(query);
  }

  @Test
  void searchFailuresReturnServiceUnavailable() {
    var query = new CatalogSearchQuery(null, "Science", 20);
    when(catalogUseCase.searchCatalogs(query))
        .thenThrow(new CatalogSearchException("Unavailable", new IOException("Disconnected")));

    client
        .get()
        .uri("/api/v1/search/catalogs?name=Science")
        .exchange()
        .expectStatus()
        .isEqualTo(503)
        .expectBody()
        .isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/api/v1/search/catalogs?id=invalid",
        "/api/v1/search/catalogs?limit=0",
        "/api/v1/search/catalogs?limit=101",
        "/api/v1/search/catalogs?limit=abc",
        "/api/v1/search/catalogs?name=",
        "/api/v1/search/catalogs?name=%20",
        "/api/v1/search/catalogs?name=%09"
      })
  void invalidRequestsReturnBadRequest(String uri) {
    client.get().uri(URI.create(uri)).exchange().expectStatus().isBadRequest();
    verifyNoInteractions(catalogUseCase);
  }
}
