package org.abondar.experimental.bookstore.search.book.adapter.in.event;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.adapter.in.event.BaseEventAdapter;
import org.abondar.experimental.bookstore.search.book.application.port.in.DeleteBookUseCase;
import org.abondar.experimental.bookstore.search.book.application.port.in.UpsertBookContentUseCase;
import org.abondar.experimental.bookstore.search.book.application.port.in.UpsertBookMetadataUseCase;
import org.abondar.experimental.bookstore.search.book.domain.BookContent;
import org.abondar.experimental.bookstore.search.book.domain.BookMetadataDocument;
import org.apache.avro.generic.GenericRecord;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookEventAdapter extends BaseEventAdapter {

  private final UpsertBookMetadataUseCase upsertBookMetadataUseCase;

  private final UpsertBookContentUseCase upsertBookContentUseCase;

  private final DeleteBookUseCase deleteBookUseCase;

  private final BookDecoder bookDecoder;

  public GenericRecord decode(byte[] payload) throws IOException {
    return decodeEvent(payload, bookDecoder);
  }

  public void upsertMetadata(GenericRecord record) {
    var book =
        new BookMetadataDocument(
            record.get("bookId").toString(),
            record.get("isbn").toString(),
            record.get("title").toString(),
            nullableText(record, "description"),
            nullableText(record, "catalogId"));
    upsertBookMetadataUseCase.upsertBookMetadata(book);
  }

  public void upsertContent(GenericRecord record) {
    var content =
        new BookContent(
            record.get("bookId").toString(),
            record.get("format").toString(),
            record.get("storageKey").toString(),
            record.get("contentType").toString(),
            nullableText(record, "originalFilename"),
            Long.parseLong(record.get("sizeBytes").toString()));
    upsertBookContentUseCase.upsertBookContent(content);
  }

  public void delete(GenericRecord record) {
    deleteBookUseCase.deleteBook(record.get("bookId").toString());
  }

  private static String nullableText(GenericRecord record, String field) {
    var value = record.get(field);
    return value == null ? null : value.toString();
  }
}
