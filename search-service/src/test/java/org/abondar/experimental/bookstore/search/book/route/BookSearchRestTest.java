package org.abondar.experimental.bookstore.search.book.route;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.abondar.experimental.bookstore.search.api.model.BookSearchResult;
import org.abondar.experimental.bookstore.search.book.exception.BookSearchException;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.book.query.BookSearchContentQuery;
import org.abondar.experimental.bookstore.search.book.query.BookSearchMetadataQuery;
import org.abondar.experimental.bookstore.search.route.SearchRestTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BookSearchRestTest extends SearchRestTest {

  @Test
  void metadataEndpointCallsOnlyMetadataAndMapsAllFields() {
    var bookId = UUID.randomUUID();
    var catalogId = UUID.randomUUID();
    var query =
        new BookSearchMetadataQuery(
            bookId.toString(), "0306406152", catalogId.toString(), "Java", 10);
    var book =
        new BookMetadataDocument(
            bookId.toString(), "0306406152", "Java", "Description", catalogId.toString());
    when(books.searchBookMetadata(query)).thenReturn(List.of(book));
    var response =
        client
            .get()
            .uri(
                "/api/v1/search/books?bookId="
                    + bookId
                    + "&isbn=0306406152&catalogId="
                    + catalogId
                    + "&q=Java&limit=10")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(BookSearchResult[].class)
            .returnResult()
            .getResponseBody();
    assertNotNull(response);
    assertEquals(1, response.length);
    assertEquals(bookId, response[0].getBookId());
    assertEquals(catalogId, response[0].getCatalogId());
    assertEquals("Description", response[0].getDescription());
    assertEquals("0306406152", response[0].getIsbn());
    verify(books).searchBookMetadata(query);
    verify(books, never()).searchBookContent(any());
  }

  @Test
  void contentEndpointCallsOnlyContentAndReturnsMetadata() {
    var bookId = UUID.randomUUID();
    var query = new BookSearchContentQuery(bookId.toString(), "pdf", "book.pdf", "Java", 10);
    when(books.searchBookContent(query))
        .thenReturn(
            List.of(
                new BookMetadataDocument(bookId.toString(), "0306406152", "Handbook", null, null)));
    var response =
        client
            .get()
            .uri(
                "/api/v1/search/books/content?bookId="
                    + bookId
                    + "&format=pdf&originalFilename=book.pdf&q=Java&limit=10")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(BookSearchResult[].class)
            .returnResult()
            .getResponseBody();
    assertNotNull(response);
    assertEquals(1, response.length);
    assertEquals(bookId, response[0].getBookId());
    assertEquals("Handbook", response[0].getTitle());
    verify(books).searchBookContent(query);
    verify(books, never()).searchBookMetadata(any());
  }

  @Test
  void metadataNoMatchesReturnsEmptyArrayWithDefaultLimit() {
    var query = new BookSearchMetadataQuery(null, null, null, null, 20);
    when(books.searchBookMetadata(query)).thenReturn(List.of());
    client
        .get()
        .uri("/api/v1/search/books")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody()
        .json("[]");
    verify(books, never()).searchBookContent(any());
  }

  @Test
  void contentNoMatchesReturnsEmptyArrayWithDefaultLimit() {
    var query = new BookSearchContentQuery(null, null, null, null, 20);
    when(books.searchBookContent(query)).thenReturn(List.of());
    client
        .get()
        .uri("/api/v1/search/books/content")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody()
        .json("[]");
    verify(books, never()).searchBookMetadata(any());
  }

  @Test
  void rejectsUnsupportedContentFormat() {
    client
        .get()
        .uri("/api/v1/search/books/content?format=txt")
        .exchange()
        .expectStatus()
        .isBadRequest();
    verifyNoInteractions(books);
  }

  @Test
  void metadataSearchFailureReturnsServiceUnavailable() {
    var query = new BookSearchMetadataQuery(null, null, null, "Java", 20);
    when(books.searchBookMetadata(query))
        .thenThrow(
            new BookSearchException("Metadata unavailable", new IOException("Disconnected")));

    client
        .get()
        .uri("/api/v1/search/books?q=Java")
        .exchange()
        .expectStatus()
        .isEqualTo(503)
        .expectBody()
        .isEmpty();
    verify(books, never()).searchBookContent(any());
  }

  @Test
  void contentSearchFailureReturnsServiceUnavailable() {
    var query = new BookSearchContentQuery(null, null, null, "Java", 20);
    when(books.searchBookContent(query))
        .thenThrow(new BookSearchException("Content unavailable", new IOException("Disconnected")));

    client
        .get()
        .uri("/api/v1/search/books/content?q=Java")
        .exchange()
        .expectStatus()
        .isEqualTo(503)
        .expectBody()
        .isEmpty();
    verify(books, never()).searchBookMetadata(any());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/api/v1/search/books?bookId=invalid",
        "/api/v1/search/books?catalogId=invalid",
        "/api/v1/search/books?limit=0",
        "/api/v1/search/books?limit=101",
        "/api/v1/search/books?q=%20",
        "/api/v1/search/books?q=%09",
        "/api/v1/search/books?q=%0A",
        "/api/v1/search/books?q=%0B",
        "/api/v1/search/books/content?bookId=invalid",
        "/api/v1/search/books/content?limit=0",
        "/api/v1/search/books/content?limit=101"
      })
  void invalidSearchRequestsReturnBadRequest(String uri) {
    client.get().uri(URI.create(uri)).exchange().expectStatus().isBadRequest();
    verifyNoInteractions(books);
  }

  @Test
  void singleLetterTextIsAValidSearch() {
    var query = new BookSearchMetadataQuery(null, null, null, "n", 20);
    when(books.searchBookMetadata(query)).thenReturn(List.of());
    client.get().uri("/api/v1/search/books?q=n").exchange().expectStatus().isOk();
    verify(books).searchBookMetadata(query);
  }
}
