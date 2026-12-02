package org.abondar.experimental.bookstore.search.catalog.service;

import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.service.BookEventService;
import org.abondar.experimental.bookstore.search.catalog.exception.CatalogEventException;
import org.abondar.experimental.bookstore.search.config.OpenSearchProperties;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.OpenSearchException;
import org.opensearch.client.opensearch.core.DeleteRequest;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CatalogEventService {

  private final OpenSearchProperties properties;
  private final OpenSearchClient client;
  private final BookEventService bookEventService;

  public void upsertCatalog(String catalogId, String catalogName) {
    try {
      client.index(
          request ->
              request
                  .index(properties.catalogIndex())
                  .id(catalogId)
                  .document(Map.of("catalogId", catalogId, "name", catalogName)));
    } catch (IOException | OpenSearchException exception) {
      throw new CatalogEventException("Could not index catalog " + catalogId, exception);
    }
  }

  public void deleteCatalog(String catalogId) {
    try {
      client.delete(
          DeleteRequest.of(request -> request.index(properties.catalogIndex()).id(catalogId)));
    } catch (IOException | OpenSearchException exception) {
      throw new CatalogEventException("Could not delete catalog " + catalogId, exception);
    }
    bookEventService.unlinkCatalogId(catalogId);
  }
}
