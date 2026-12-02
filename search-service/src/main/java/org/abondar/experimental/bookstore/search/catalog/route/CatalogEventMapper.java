package org.abondar.experimental.bookstore.search.catalog.route;

import org.abondar.experimental.bookstore.events.avro.CatalogDeleted;
import org.abondar.experimental.bookstore.events.avro.CatalogUpserted;
import org.abondar.experimental.bookstore.search.catalog.CatalogDocument;
import org.abondar.experimental.bookstore.search.route.AvroEventDecoder;
import org.apache.camel.Exchange;

final class CatalogEventMapper {
  static final AvroEventDecoder DECODER =
      new AvroEventDecoder(CatalogUpserted.getClassSchema(), CatalogDeleted.getClassSchema());

  private CatalogEventMapper() {}

  static CatalogDocument catalog(Exchange exchange) {
    var record = AvroEventDecoder.decoded(exchange);
    return new CatalogDocument(record.get("catalogId").toString(), record.get("name").toString());
  }

  static String catalogId(Exchange exchange) {
    return AvroEventDecoder.decoded(exchange).get("catalogId").toString();
  }
}
