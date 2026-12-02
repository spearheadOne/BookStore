package org.abondar.experimental.bookstore.search.book.content;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import org.abondar.experimental.bookstore.search.book.exception.BookContentEventException;
import org.abondar.experimental.bookstore.search.book.exception.BookMetadataEventException;
import org.abondar.experimental.bookstore.search.book.model.BookContent;
import org.abondar.experimental.bookstore.search.book.model.BookContentDocument;
import org.abondar.experimental.bookstore.search.book.service.BookEventService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookContentServiceTest {

  @Mock private BookEventService bookEventService;
  @Mock private S3BookContent storage;
  @Mock private BookContentParser parser;
  @Mock private InputStream stream;
  @InjectMocks private BookContentService service;

  private final BookContent content =
      new BookContent("book-id", "pdf", "key", "application/pdf", null, 100);

  @Test
  void parsesIndexesAndClosesDownload() throws IOException {
    var document = new BookContentDocument("book-id", "pdf", null, "Text");
    when(storage.downloadBookContent(content)).thenReturn(stream);
    when(parser.parse(content, stream)).thenReturn(document);

    service.upsertBookContent(content);

    verify(bookEventService).upsertBookContent(document);
    verify(stream).close();
  }

  @Test
  void parseFailureClosesDownloadAndDoesNotIndex() throws IOException {
    var failure = new BookContentEventException("Invalid book", new IllegalStateException());
    when(storage.downloadBookContent(content)).thenReturn(stream);
    when(parser.parse(content, stream)).thenThrow(failure);

    assertSame(
        failure,
        assertThrows(BookContentEventException.class, () -> service.upsertBookContent(content)));

    verify(stream).close();
    verifyNoInteractions(bookEventService);
  }

  @Test
  void indexingFailureClosesDownload() throws IOException {
    var document = new BookContentDocument("book-id", "pdf", null, "Text");
    var failure = new BookMetadataEventException("OpenSearch unavailable");
    when(storage.downloadBookContent(content)).thenReturn(stream);
    when(parser.parse(content, stream)).thenReturn(document);
    doThrow(failure).when(bookEventService).upsertBookContent(document);

    assertSame(
        failure,
        assertThrows(BookMetadataEventException.class, () -> service.upsertBookContent(content)));

    verify(stream).close();
  }

  @Test
  void closeFailureRetainsCauseForRetries() throws IOException {
    when(storage.downloadBookContent(content)).thenReturn(stream);
    var cause = new IOException("Connection close failed");
    doThrow(cause).when(stream).close();

    var failure =
        assertThrows(BookMetadataEventException.class, () -> service.upsertBookContent(content));

    assertSame(cause, failure.getCause());
  }
}
