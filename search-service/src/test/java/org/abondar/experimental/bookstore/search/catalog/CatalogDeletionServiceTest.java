package org.abondar.experimental.bookstore.search.catalog;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.abondar.experimental.bookstore.search.book.BookIndexService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogDeletionServiceTest {

  @Mock private CatalogService catalogs;
  @Mock private BookIndexService bookIndexService;
  @InjectMocks private CatalogDeletionService service;

  @Test
  void deletesCatalog() {
    service.deleteCatalog("catalog-id");
    var order = inOrder(catalogs, bookIndexService);
    order.verify(catalogs).deleteCatalog("catalog-id");
    order.verify(bookIndexService).unlinkCatalogId("catalog-id");
    verifyNoMoreInteractions(catalogs, bookIndexService);
  }

  @Test
  void deletionFailurePropagatesToRoute() {
    var failure = new UncheckedIOException(new IOException("Unavailable"));
    doThrow(failure).when(catalogs).deleteCatalog("catalog-id");
    assertSame(
        failure,
        assertThrows(UncheckedIOException.class, () -> service.deleteCatalog("catalog-id")));
    verifyNoInteractions(bookIndexService);
  }

  @Test
  void unlinkFailurePropagatesAfterCatalogDeletion() {
    var failure = new UncheckedIOException(new IOException("Cleanup unavailable"));
    doThrow(failure).when(bookIndexService).unlinkCatalogId("catalog-id");

    assertSame(
        failure,
        assertThrows(UncheckedIOException.class, () -> service.deleteCatalog("catalog-id")));

    var order = inOrder(catalogs, bookIndexService);
    order.verify(catalogs).deleteCatalog("catalog-id");
    order.verify(bookIndexService).unlinkCatalogId("catalog-id");
  }

  @Test
  void failedCleanupCanBeRetriedAfterCatalogWasDeleted() {
    doThrow(new IllegalStateException("Partial update failed"))
        .doNothing()
        .when(bookIndexService)
        .unlinkCatalogId("catalog-id");

    assertThrows(IllegalStateException.class, () -> service.deleteCatalog("catalog-id"));
    service.deleteCatalog("catalog-id");

    verify(catalogs, times(2)).deleteCatalog("catalog-id");
    verify(bookIndexService, times(2)).unlinkCatalogId("catalog-id");
  }
}
