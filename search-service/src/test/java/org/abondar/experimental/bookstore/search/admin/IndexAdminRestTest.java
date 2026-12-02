package org.abondar.experimental.bookstore.search.admin;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.abondar.experimental.bookstore.search.admin.exception.IndexCreationFailedException;
import org.abondar.experimental.bookstore.search.admin.exception.IndexDeletionFailedException;
import org.abondar.experimental.bookstore.search.route.SearchRestTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class IndexAdminRestTest extends SearchRestTest {
  private static final String PATH = "/internal/api/v1/indexes";

  @Test
  void createsIndexes() {
    client.post().uri(PATH).exchange().expectStatus().isCreated().expectBody().isEmpty();
    verify(indexes).createIndexes();
    verify(indexes, never()).deleteIndexes();
  }

  @Test
  void deletesIndexes() {
    client.delete().uri(PATH).exchange().expectStatus().isNoContent().expectBody().isEmpty();
    verify(indexes).deleteIndexes();
    verify(indexes, never()).createIndexes();
  }

  @Test
  void creationFailureReturnsServiceUnavailable() {
    doThrow(new IndexCreationFailedException()).when(indexes).createIndexes();
    client.post().uri(PATH).exchange().expectStatus().isEqualTo(503).expectBody().isEmpty();
  }

  @Test
  void deletionFailureReturnsServiceUnavailable() {
    doThrow(new IndexDeletionFailedException()).when(indexes).deleteIndexes();
    client.delete().uri(PATH).exchange().expectStatus().isEqualTo(503).expectBody().isEmpty();
  }

  @Test
  void rejectsUnsupportedMethod() {
    client.get().uri(PATH).exchange().expectStatus().isEqualTo(405);
    verifyNoInteractions(indexes);
  }

  @Test
  void rejectsAuthenticatedReaderOnIndexWrites() {
    client
        .post()
        .uri(PATH)
        .header(HttpHeaders.AUTHORIZATION, "Bearer reader-token")
        .exchange()
        .expectStatus()
        .isForbidden();
    client
        .delete()
        .uri(PATH)
        .header(HttpHeaders.AUTHORIZATION, "Bearer reader-token")
        .exchange()
        .expectStatus()
        .isForbidden();
    verifyNoInteractions(indexes);
  }
}
