package org.abondar.experimental.bookstore.search.route;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.exception.BookContentEventException;
import org.apache.avro.message.BadHeaderException;
import org.apache.camel.Exchange;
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
public class KafkaDelivery {
  private final KafkaProperties kafka;
  private final DeadLetterPublishingRecoverer deadLetters;

  public String consumerEndpoint(String topic) {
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

  private static byte[] payload(Exchange exchange) {
    return exchange.getMessage().getBody(byte[].class);
  }

  public static void commit(Exchange exchange) {
    exchange.getMessage().getHeader(KafkaConstants.MANUAL_COMMIT, KafkaManualCommit.class).commit();
  }

  void publishDeadLetter(Exchange exchange) {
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

  static boolean isPermanent(Exchange exchange) {
    var failure = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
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
