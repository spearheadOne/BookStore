package org.abondar.experimental.bookstore.search.index.adapter.in;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.abondar.experimental.bookstore.search.adapter.in.rest.SearchRestTest;
import org.abondar.experimental.bookstore.search.index.application.exception.IndexCreationFailedException;
import org.abondar.experimental.bookstore.search.index.application.exception.IndexDeletionFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class IndexRestTest extends SearchRestTest {
  private static final String PATH = "/internal/api/v1/indexes";

  @Test
  void createsIndexes() {
    client.post().uri(PATH).exchange().expectStatus().isCreated().expectBody().isEmpty();
    verify(createIndexUseCase).createIndexes();
    verifyNoInteractions(deleteIndexUseCase);
  }

  @Test
  void deletesIndexes() {
    client.delete().uri(PATH).exchange().expectStatus().isNoContent().expectBody().isEmpty();
    verify(deleteIndexUseCase).deleteIndexes();
    verifyNoInteractions(createIndexUseCase);
  }

  @Test
  void creationFailureReturnsServiceUnavailable() {
    doThrow(new IndexCreationFailedException()).when(createIndexUseCase).createIndexes();
    client.post().uri(PATH).exchange().expectStatus().isEqualTo(503).expectBody().isEmpty();
  }

  @Test
  void deletionFailureReturnsServiceUnavailable() {
    doThrow(new IndexDeletionFailedException()).when(deleteIndexUseCase).deleteIndexes();
    client.delete().uri(PATH).exchange().expectStatus().isEqualTo(503).expectBody().isEmpty();
  }

  @Test
  void rejectsUnsupportedMethod() {
    client.get().uri(PATH).exchange().expectStatus().isEqualTo(405);
    verifyNoInteractions(createIndexUseCase, deleteIndexUseCase);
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
    verifyNoInteractions(createIndexUseCase, deleteIndexUseCase);
  }
}
