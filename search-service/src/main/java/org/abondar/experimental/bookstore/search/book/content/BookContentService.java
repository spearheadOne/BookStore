package org.abondar.experimental.bookstore.search.book.content;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.BookIndexService;
import org.abondar.experimental.bookstore.search.book.exception.BookMetadataEventException;
import org.abondar.experimental.bookstore.search.book.model.BookContent;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BookContentService {
  private final BookIndexService bookIndexService;
  private final S3BookContent storage;
  private final BookContentParser parser;

  public void upsertBookContent(BookContent content) {
    try (var stream = storage.downloadBookContent(content)) {
      bookIndexService.upsertBookContent(parser.parse(content, stream));
    } catch (IOException exception) {
      throw new BookMetadataEventException(
          "Could not close content stream for book " + content.bookId(), exception);
    }
  }
}
