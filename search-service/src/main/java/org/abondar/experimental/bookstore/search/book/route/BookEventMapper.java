package org.abondar.experimental.bookstore.search.book.route;

import org.abondar.experimental.bookstore.events.avro.BookContentAvailable;
import org.abondar.experimental.bookstore.events.avro.BookDeleted;
import org.abondar.experimental.bookstore.events.avro.BookMetadataUpserted;
import org.abondar.experimental.bookstore.search.book.model.BookContent;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.route.AvroEventDecoder;
import org.apache.avro.generic.GenericRecord;
import org.apache.camel.Exchange;

final class BookEventMapper {
  static final AvroEventDecoder DECODER =
      new AvroEventDecoder(
          BookMetadataUpserted.getClassSchema(),
          BookDeleted.getClassSchema(),
          BookContentAvailable.getClassSchema());

  private BookEventMapper() {}

  static BookMetadataDocument bookMetadata(Exchange exchange) {
    var record = AvroEventDecoder.decoded(exchange);
    return new BookMetadataDocument(
        record.get("bookId").toString(),
        record.get("isbn").toString(),
        record.get("title").toString(),
        nullableText(record, "description"),
        nullableText(record, "catalogId"));
  }

  static BookContent bookContent(Exchange exchange) {
    var record = AvroEventDecoder.decoded(exchange);
    return new BookContent(
        record.get("bookId").toString(),
        record.get("format").toString(),
        record.get("storageKey").toString(),
        record.get("contentType").toString(),
        nullableText(record, "originalFilename"),
        Long.parseLong(record.get("sizeBytes").toString()));
  }

  static String bookId(Exchange exchange) {
    return AvroEventDecoder.decoded(exchange).get("bookId").toString();
  }

  private static String nullableText(GenericRecord record, String field) {
    var value = record.get(field);
    return value == null ? null : value.toString();
  }
}
