package org.abondar.experimental.bookstore.search.book.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.abondar.experimental.bookstore.search.book.model.BookContentDocument;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.book.query.BookSearchContentQuery;
import org.abondar.experimental.bookstore.search.book.query.BookSearchMetadataQuery;
import org.abondar.experimental.bookstore.search.support.OpenSearchTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookSearchIntegrationTest extends OpenSearchTestSupport {
  private BookSearchService bookSearch;
  private BookEventService bookEvents;

  @BeforeEach
  void setUpSearch() {
    adminService.createIndexes();
    bookSearch = new BookSearchService(properties, client);
    bookEvents = new BookEventService(properties, client);
  }

  @Test
  void metadataSearchUsesOnlyMetadataAndAppliesItsFilters() throws IOException {
    var catalog = UUID.randomUUID().toString();
    var title =
        new BookMetadataDocument(
            UUID.randomUUID().toString(), "0306406152", "Java guide", null, catalog);
    var description =
        new BookMetadataDocument(
            UUID.randomUUID().toString(), "9780134685991", "Handbook", "Java examples", catalog);
    var other =
        new BookMetadataDocument(
            UUID.randomUUID().toString(), "9780321349606", "Other", null, null);
    for (var book : List.of(title, description, other)) bookEvents.upsertBookMetadata(book);
    refresh();
    client.indices().delete(request -> request.index(properties.bookContentIndex()));

    var results =
        bookSearch.searchBookMetadata(new BookSearchMetadataQuery(null, null, catalog, "java", 10));
    assertEquals(Set.of(title, description), Set.copyOf(results));
    assertEquals(
        List.of(title),
        bookSearch.searchBookMetadata(
            new BookSearchMetadataQuery(title.bookId(), title.isbn(), catalog, "Java", 10)));
    assertTrue(
        bookSearch
            .searchBookMetadata(new BookSearchMetadataQuery(null, null, null, "missingword", 10))
            .isEmpty());
  }

  @Test
  void contentSearchLoadsFullMetadataByMatchingIdsWithoutSearchingMetadataText()
      throws IOException {
    var book =
        new BookMetadataDocument(
            UUID.randomUUID().toString(),
            "0306406152",
            "Handbook",
            "Description",
            UUID.randomUUID().toString());
    var titleOnly =
        new BookMetadataDocument(UUID.randomUUID().toString(), "9780134685991", "Java", null, null);
    bookEvents.upsertBookMetadata(book);
    bookEvents.upsertBookMetadata(titleOnly);
    bookEvents.upsertBookContent(
        new BookContentDocument(book.bookId(), "pdf", "Book.pdf", "Java examples"));
    bookEvents.upsertBookContent(
        new BookContentDocument(book.bookId(), "epub", "Book.epub", "Java examples"));
    bookEvents.upsertBookContent(
        new BookContentDocument(titleOnly.bookId(), "pdf", "Other.pdf", "Kotlin examples"));
    refresh();

    assertEquals(
        List.of(book),
        bookSearch.searchBookContent(
            new BookSearchContentQuery(null, "pdf", "Book.pdf", "Java", 10)));
    assertEquals(
        List.of(book),
        bookSearch.searchBookContent(new BookSearchContentQuery(null, null, null, "Java", 10)));
    assertTrue(
        bookSearch
            .searchBookContent(new BookSearchContentQuery(null, "pdf", "book.pdf", "Java", 10))
            .isEmpty());
    assertTrue(
        bookSearch
            .searchBookContent(new BookSearchContentQuery(null, "rtf", null, "Java", 10))
            .isEmpty());
  }

  private void refresh() throws IOException {
    client
        .indices()
        .refresh(
            request ->
                request.index(properties.bookMetadataIndex(), properties.bookContentIndex()));
  }
}
