package org.abondar.experimental.bookstore.search.route;

import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.abondar.experimental.bookstore.events.avro.BookContentAvailable;
import org.abondar.experimental.bookstore.events.avro.BookDeleted;
import org.abondar.experimental.bookstore.events.avro.BookMetadataUpserted;
import org.abondar.experimental.bookstore.events.avro.CatalogDeleted;
import org.abondar.experimental.bookstore.events.avro.CatalogUpserted;
import org.abondar.experimental.bookstore.search.book.model.BookContent;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.message.BinaryMessageDecoder;
import org.apache.camel.Exchange;
import org.apache.camel.Predicate;

@Slf4j
public final class IndexingEvents {
  private static final String DECODED_EVENT = "decodedEvent";
  private static final BinaryMessageDecoder<GenericRecord> BOOK_DECODER =
      decoder(
          BookMetadataUpserted.getClassSchema(),
          BookDeleted.getClassSchema(),
          BookContentAvailable.getClassSchema());
  private static final BinaryMessageDecoder<GenericRecord> CATALOG_DECODER =
      decoder(CatalogUpserted.getClassSchema(), CatalogDeleted.getClassSchema());

  private IndexingEvents() {}

  public static void decodeBook(Exchange exchange) throws IOException {
    decode(exchange, BOOK_DECODER);
  }

  public static void decodeCatalog(Exchange exchange) throws IOException {
    decode(exchange, CATALOG_DECODER);
  }

  public static Predicate eventIs(String name) {
    return exchange -> decoded(exchange).getSchema().getName().equals(name);
  }

  public static BookMetadataDocument bookMetadata(Exchange exchange) {
    var record = decoded(exchange);
    return new BookMetadataDocument(
        record.get("bookId").toString(),
        record.get("isbn").toString(),
        record.get("title").toString(),
        nullableText(record, "description"),
        nullableText(record, "catalogId"));
  }

  public static BookContent bookContent(Exchange exchange) {
    var record = decoded(exchange);
    return new BookContent(
        record.get("bookId").toString(),
        record.get("format").toString(),
        record.get("storageKey").toString(),
        record.get("contentType").toString(),
        nullableText(record, "originalFilename"),
        Long.parseLong(record.get("sizeBytes").toString()));
  }

  public static String id(Exchange exchange, String field) {
    return decoded(exchange).get(field).toString();
  }

  public static String catalogName(Exchange exchange) {
    return decoded(exchange).get("name").toString();
  }

  private static BinaryMessageDecoder<GenericRecord> decoder(Schema... schemas) {
    var decoder = new BinaryMessageDecoder<GenericRecord>(GenericData.get(), null);
    for (var schema : schemas) {
      decoder.addSchema(schema);
    }
    return decoder;
  }

  private static void decode(Exchange exchange, BinaryMessageDecoder<GenericRecord> decoder)
      throws IOException {
    var record = decoder.decode(exchange.getMessage().getBody(byte[].class));
    // Keep the original payload in the message for dead-letter publishing.
    exchange.setProperty(DECODED_EVENT, record);
    log.info(
        "Received {} event {} occurred at {}",
        record.getSchema().getName(),
        record.get("eventId"),
        record.get("occurredAt"));
  }

  private static GenericRecord decoded(Exchange exchange) {
    return exchange.getProperty(DECODED_EVENT, GenericRecord.class);
  }

  private static String nullableText(GenericRecord record, String field) {
    var value = record.get(field);
    return value == null ? null : value.toString();
  }
}
