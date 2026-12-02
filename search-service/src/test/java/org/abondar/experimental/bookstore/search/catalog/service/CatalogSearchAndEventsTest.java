package org.abondar.experimental.bookstore.search.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.book.service.BookEventService;
import org.abondar.experimental.bookstore.search.catalog.CatalogDocument;
import org.abondar.experimental.bookstore.search.catalog.CatalogSearchQuery;
import org.abondar.experimental.bookstore.search.catalog.exception.CatalogEventException;
import org.abondar.experimental.bookstore.search.catalog.exception.CatalogSearchException;
import org.abondar.experimental.bookstore.search.config.OpenSearchConfig;
import org.abondar.experimental.bookstore.search.support.OpenSearchTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.OpenSearchException;

class CatalogSearchAndEventsTest extends OpenSearchTestSupport {

  private CatalogSearchService catalogSearch;
  private CatalogEventService catalogEvents;

  @BeforeEach
  void setUpCatalogServices() {
    catalogSearch = new CatalogSearchService(properties, client);
    catalogEvents =
        new CatalogEventService(properties, client, new BookEventService(properties, client));
    adminService.createIndexes();
  }

  @Test
  void upsertsStructuredCatalogDocument() throws IOException {
    var id = UUID.randomUUID().toString();

    catalogEvents.upsertCatalog(id, "Science Fiction");

    assertEquals(Map.of("catalogId", id, "name", "Science Fiction"), findCatalog(id));
  }

  @Test
  void replacesCatalogNameWithoutCreatingDuplicateDocuments() throws IOException {
    var id = UUID.randomUUID().toString();
    catalogEvents.upsertCatalog(id, "Original name");

    catalogEvents.upsertCatalog(id, "Updated name");
    catalogEvents.upsertCatalog(id, "Updated name");

    client.indices().refresh(request -> request.index(properties.catalogIndex()));
    assertEquals(1L, client.count(request -> request.index(properties.catalogIndex())).count());
    assertEquals("Updated name", findCatalog(id).get("name"));
  }

  @Test
  void deletingMissingCatalogCanBeRepeated() throws IOException {
    var id = UUID.randomUUID().toString();
    catalogEvents.deleteCatalog(id);
    catalogEvents.deleteCatalog(id);
    assertFalse(
        client.get(request -> request.index(properties.catalogIndex()).id(id), Map.class).found());
  }

  @Test
  void repeatedDeletionPreservesBooksAndOtherCatalogs() throws IOException {
    var id = UUID.randomUUID().toString();
    var other = UUID.randomUUID().toString();
    catalogEvents.upsertCatalog(id, "Delete this");
    catalogEvents.upsertCatalog(other, "Keep this");
    var book =
        new BookMetadataDocument(UUID.randomUUID().toString(), "0306406152", "Book", null, id);
    new BookEventService(properties, client).upsertBookMetadata(book);

    catalogEvents.deleteCatalog(id);
    catalogEvents.deleteCatalog(id);

    assertFalse(
        client.get(request -> request.index(properties.catalogIndex()).id(id), Map.class).found());
    assertEquals("Keep this", findCatalog(other).get("name"));
    var survivingBook =
        client.get(
            request -> request.index(properties.bookMetadataIndex()).id(book.bookId()),
            BookMetadataDocument.class);
    assertTrue(survivingBook.found());
    assertNull(survivingBook.source().catalogId());
  }

  @Test
  void connectionFailuresKeepTheirCauses() throws IOException {
    try (var server = new ServerSocket(0);
        var unavailableTransport =
            new OpenSearchConfig()
                .openSearchTransport(
                    properties("http://localhost:" + server.getLocalPort(), "unavailable"))) {
      var unavailableClient = new OpenSearchClient(unavailableTransport);
      var unavailableEvents =
          new CatalogEventService(
              properties, unavailableClient, new BookEventService(properties, unavailableClient));
      var unavailableSearch = new CatalogSearchService(properties, unavailableClient);

      var upsert =
          assertThrows(
              CatalogEventException.class, () -> unavailableEvents.upsertCatalog("id", "Catalog"));
      var deletion =
          assertThrows(CatalogEventException.class, () -> unavailableEvents.deleteCatalog("id"));

      assertNotNull(upsert.getCause());
      assertNotNull(deletion.getCause());
      var search =
          assertThrows(
              CatalogSearchException.class,
              () -> unavailableSearch.searchCatalogs(new CatalogSearchQuery(null, "Science", 20)));
      assertNotNull(search.getCause());
    }
  }

  @Test
  void searchesAnalyzedNameWithoutAnId() throws IOException {
    var science = saveCatalog("Science Fiction");
    var historical = saveCatalog("Historical Fiction");
    saveCatalog("Cooking");
    refreshCatalogs();

    var results = catalogSearch.searchCatalogs(new CatalogSearchQuery(null, "FICTION", 20));

    assertEquals(Set.of(science, historical), Set.copyOf(results));
    assertEquals(2, results.size());
    assertTrue(catalogSearch.searchCatalogs(new CatalogSearchQuery(null, "Fict", 20)).isEmpty());
  }

  @Test
  void searchesByIdAloneAndCombinesIdAndNameWithAnd() throws IOException {
    var science = saveCatalog("Science Fiction");
    saveCatalog("Cooking");
    refreshCatalogs();

    assertEquals(
        List.of(science),
        catalogSearch.searchCatalogs(new CatalogSearchQuery(science.catalogId(), null, 20)));
    assertEquals(
        List.of(science),
        catalogSearch.searchCatalogs(new CatalogSearchQuery(science.catalogId(), "fiction", 20)));
    assertTrue(
        catalogSearch
            .searchCatalogs(new CatalogSearchQuery(science.catalogId(), "Cooking", 20))
            .isEmpty());
  }

  @Test
  void unknownIdAndNameReturnEmptyResults() throws IOException {
    saveCatalog("Science Fiction");
    refreshCatalogs();

    assertTrue(
        catalogSearch
            .searchCatalogs(new CatalogSearchQuery(UUID.randomUUID().toString(), null, 20))
            .isEmpty());
    assertTrue(
        catalogSearch.searchCatalogs(new CatalogSearchQuery(null, "missingword", 20)).isEmpty());
  }

  @Test
  void appliesLimitsAboveAndBelowTheOpenSearchDefault() throws IOException {
    for (int i = 0; i < 18; i++) {
      saveCatalog("Science " + i);
    }
    refreshCatalogs();

    assertEquals(15, catalogSearch.searchCatalogs(new CatalogSearchQuery(null, null, 15)).size());
    assertEquals(
        1, catalogSearch.searchCatalogs(new CatalogSearchQuery(null, "Science", 1)).size());
  }

  @Test
  void missingIndexSearchRetainsTheOpenSearchCause() throws IOException {
    client.indices().delete(request -> request.index(properties.catalogIndex()));

    var failure =
        assertThrows(
            CatalogSearchException.class,
            () -> catalogSearch.searchCatalogs(new CatalogSearchQuery(null, null, 20)));

    assertEquals(404, ((OpenSearchException) failure.getCause()).status());
  }

  private CatalogDocument saveCatalog(String name) {
    var document = new CatalogDocument(UUID.randomUUID().toString(), name);
    catalogEvents.upsertCatalog(document.catalogId(), document.name());
    return document;
  }

  private void refreshCatalogs() throws IOException {
    client.indices().refresh(request -> request.index(properties.catalogIndex()));
  }

  private Map<?, ?> findCatalog(String id) throws IOException {
    var result = client.get(request -> request.index(properties.catalogIndex()).id(id), Map.class);
    assertTrue(result.found());
    return result.source();
  }
}
