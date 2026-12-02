package org.abondar.experimental.bookstore.search.route;

import java.io.IOException;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.message.BinaryMessageDecoder;
import org.apache.camel.Exchange;
import org.apache.camel.Predicate;
import org.apache.camel.Processor;

@Slf4j
public final class AvroEventDecoder implements Processor {
  private static final String DECODED_EVENT = "decodedEvent";
  private final BinaryMessageDecoder<GenericRecord> decoder =
      new BinaryMessageDecoder<>(GenericData.get(), null);

  public AvroEventDecoder(Schema... schemas) {
    for (var schema : schemas) {
      decoder.addSchema(schema);
    }
  }

  @Override
  public void process(Exchange exchange) throws IOException {
    var record = decoder.decode(exchange.getMessage().getBody(byte[].class));
    // Keep the original payload in the message for dead-letter publishing.
    exchange.setProperty(DECODED_EVENT, record);
    log.info(
        "Received {} event {} occurred at {}",
        record.getSchema().getName(),
        record.get("eventId"),
        record.get("occurredAt"));
  }

  public static Predicate eventIs(String name) {
    return exchange -> decoded(exchange).getSchema().getName().equals(name);
  }

  public static GenericRecord decoded(Exchange exchange) {
    return exchange.getProperty(DECODED_EVENT, GenericRecord.class);
  }
}
