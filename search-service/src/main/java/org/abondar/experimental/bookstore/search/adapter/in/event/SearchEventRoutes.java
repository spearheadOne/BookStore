package org.abondar.experimental.bookstore.search.adapter.in.event;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.adapter.in.event.BookEventAdapter;
import org.abondar.experimental.bookstore.search.book.application.exception.BookContentEventException;
import org.abondar.experimental.bookstore.search.catalog.adapter.in.event.CatalogEventAdapter;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.message.BadHeaderException;
import org.apache.camel.Exchange;
import org.apache.camel.Predicate;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.kafka.KafkaConstants;
import org.apache.camel.component.kafka.consumer.KafkaManualCommit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.record.TimestampType;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.opensearch.client.opensearch._types.OpenSearchException;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SearchEventRoutes extends RouteBuilder {
  private static final String DEAD_LETTER = "direct:indexingDeadLetter";
  private static final String BOOK_EVENTS = "direct:applyBookEvent";
  private static final String CATALOG_EVENTS = "direct:applyCatalogEvent";
  private static final String DECODED_EVENT = "decodedEvent";

  private final KafkaProperties kafka;
  private final TopicProperties topics;
  private final BookEventAdapter books;
  private final CatalogEventAdapter catalogs;
  private final DeadLetterPublishingRecoverer deadLetters;

  @Override
  public void configure() {
    errorHandler(
        deadLetterChannel(DEAD_LETTER)
            .deadLetterHandleNewException(false)
            .maximumRedeliveries(Math.toIntExact(topics.maxAttempts()))
            .redeliveryDelay(topics.backoffInterval())
            .maximumRedeliveryDelay(-1));

    onException(Exception.class)
        .onWhen(
            exchange ->
                isPermanent(exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class)))
        .maximumRedeliveries(0);

    // Keep commits on the Kafka polling thread and outside the indexing retry handler.
    from(kafkaConsumer(topics.bookTopic()))
        .routeId("consume-book-events")
        .errorHandler(noErrorHandler())
        .to(BOOK_EVENTS)
        .process(SearchEventRoutes::commit);
    from(kafkaConsumer(topics.catalogTopic()))
        .routeId("consume-catalog-events")
        .errorHandler(noErrorHandler())
        .to(CATALOG_EVENTS)
        .process(SearchEventRoutes::commit);

    from(BOOK_EVENTS)
        .routeId("index-book-events")
        .process(exchange -> exchange.setProperty(DECODED_EVENT, books.decode(payload(exchange))))
        .choice()
        .when(eventIs("BookMetadataUpserted"))
        .process(exchange -> books.upsertMetadata(decoded(exchange)))
        .when(eventIs("BookContentAvailable"))
        .process(exchange -> books.upsertContent(decoded(exchange)))
        .when(eventIs("BookDeleted"))
        .process(exchange -> books.delete(decoded(exchange)))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported book event")
        .end();

    from(CATALOG_EVENTS)
        .routeId("index-catalog-events")
        .process(
            exchange -> exchange.setProperty(DECODED_EVENT, catalogs.decode(payload(exchange))))
        .choice()
        .when(eventIs("CatalogUpserted"))
        .process(exchange -> catalogs.upsert(decoded(exchange)))
        .when(eventIs("CatalogDeleted"))
        .process(exchange -> catalogs.delete(decoded(exchange)))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported catalog event")
        .end();

    from(DEAD_LETTER)
        .routeId("dead-letter-indexing-event")
        .errorHandler(noErrorHandler())
        .process(this::publishDeadLetter)
        .process(SearchEventRoutes::commit);
  }

  private String kafkaConsumer(String topic) {
    return "kafka:"
        + topic
        + "?brokers="
        + String.join(",", kafka.getBootstrapServers())
        + "&groupId="
        + kafka.getConsumer().getGroupId()
        + "&autoOffsetReset="
        + kafka.getConsumer().getAutoOffsetReset()
        + "&additionalProperties.allow.auto.create.topics=false"
        + "&autoCommitEnable=false&allowManualCommit=true&breakOnFirstError=true"
        + "&keyDeserializer="
        + StringDeserializer.class.getName()
        + "&valueDeserializer="
        + ByteArrayDeserializer.class.getName();
  }

  private static Predicate eventIs(String name) {
    return exchange -> decoded(exchange).getSchema().getName().equals(name);
  }

  private static GenericRecord decoded(Exchange exchange) {
    return exchange.getProperty(DECODED_EVENT, GenericRecord.class);
  }

  private static byte[] payload(Exchange exchange) {
    return exchange.getMessage().getBody(byte[].class);
  }

  private static void commit(Exchange exchange) {
    exchange.getMessage().getHeader(KafkaConstants.MANUAL_COMMIT, KafkaManualCommit.class).commit();
  }

  private void publishDeadLetter(Exchange exchange) {
    var message = exchange.getMessage();
    var record =
        new ConsumerRecord<>(
            message.getHeader(KafkaConstants.TOPIC, String.class),
            message.getHeader(KafkaConstants.PARTITION, Integer.class),
            message.getHeader(KafkaConstants.OFFSET, Long.class),
            message.getHeader(KafkaConstants.TIMESTAMP, Long.class),
            TimestampType.CREATE_TIME,
            ConsumerRecord.NULL_SIZE,
            ConsumerRecord.NULL_SIZE,
            message.getHeader(KafkaConstants.KEY, String.class),
            payload(exchange),
            message.getHeader(KafkaConstants.HEADERS, Headers.class),
            Optional.empty());
    deadLetters.accept(
        record,
        new ListenerExecutionFailedException(
            "Search could not process the Kafka record",
            kafka.getConsumer().getGroupId(),
            exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class)));
  }

  private static boolean isPermanent(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof BadHeaderException
          || cause instanceof IllegalArgumentException
          || cause instanceof ClassCastException
          || cause instanceof BookContentEventException
          || (cause instanceof OpenSearchException openSearch && openSearch.status() == 400)) {
        return true;
      }
    }
    return false;
  }
}
