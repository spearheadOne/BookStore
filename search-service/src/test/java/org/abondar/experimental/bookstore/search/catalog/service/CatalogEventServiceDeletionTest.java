package org.abondar.experimental.bookstore.search.catalog.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.abondar.experimental.bookstore.search.book.service.BookEventService;
import org.abondar.experimental.bookstore.search.catalog.exception.CatalogEventException;
import org.abondar.experimental.bookstore.search.config.OpenSearchProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.core.DeleteRequest;

@ExtendWith(MockitoExtension.class)
class CatalogEventServiceDeletionTest {

  @Mock private OpenSearchProperties properties;
  @Mock private OpenSearchClient client;
  @Mock private BookEventService bookEventService;
  @InjectMocks private CatalogEventService service;

  @BeforeEach
  void setUp() {
    when(properties.catalogIndex()).thenReturn("catalog-test");
  }

  @Test
  void deletesCatalog() throws IOException {
    service.deleteCatalog("catalog-id");
    var order = inOrder(client, bookEventService);
    order.verify(client).delete(catalogDelete());
    order.verify(bookEventService).unlinkCatalogId("catalog-id");
    verifyNoMoreInteractions(client, bookEventService);
  }

  @Test
  void deletionFailurePropagatesToRoute() throws IOException {
    var cause = new IOException("Unavailable");
    doThrow(cause).when(client).delete(catalogDelete());
    var failure =
        assertThrows(CatalogEventException.class, () -> service.deleteCatalog("catalog-id"));
    assertSame(cause, failure.getCause());
    verifyNoInteractions(bookEventService);
  }

  @Test
  void unlinkFailurePropagatesAfterCatalogDeletion() throws IOException {
    var failure = new UncheckedIOException(new IOException("Cleanup unavailable"));
    doThrow(failure).when(bookEventService).unlinkCatalogId("catalog-id");

    assertSame(
        failure,
        assertThrows(UncheckedIOException.class, () -> service.deleteCatalog("catalog-id")));

    var order = inOrder(client, bookEventService);
    order.verify(client).delete(catalogDelete());
    order.verify(bookEventService).unlinkCatalogId("catalog-id");
  }

  @Test
  void failedCleanupCanBeRetriedAfterCatalogWasDeleted() throws IOException {
    doThrow(new IllegalStateException("Partial update failed"))
        .doNothing()
        .when(bookEventService)
        .unlinkCatalogId("catalog-id");

    assertThrows(IllegalStateException.class, () -> service.deleteCatalog("catalog-id"));
    service.deleteCatalog("catalog-id");

    verify(client, times(2)).delete(catalogDelete());
    verify(bookEventService, times(2)).unlinkCatalogId("catalog-id");
  }

  private static DeleteRequest catalogDelete() {
    return argThat(
        request -> request.index().equals("catalog-test") && request.id().equals("catalog-id"));
  }
}
