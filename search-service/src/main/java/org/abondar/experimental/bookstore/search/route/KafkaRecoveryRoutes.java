package org.abondar.experimental.bookstore.search.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.apache.camel.builder.RouteConfigurationBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class KafkaRecoveryRoutes extends RouteConfigurationBuilder {
  public static final String INDEXING_RETRIES = "indexing-retries";
  private static final String DEAD_LETTER = "direct:indexingDeadLetter";

  private final TopicProperties topics;
  private final KafkaDelivery kafka;

  @Override
  public void configuration() {
    var retries = routeConfiguration(INDEXING_RETRIES);
    retries.errorHandler(
        deadLetterChannel(DEAD_LETTER)
            .deadLetterHandleNewException(false)
            .maximumRedeliveries(Math.toIntExact(topics.maxAttempts()))
            .redeliveryDelay(topics.backoffInterval())
            .maximumRedeliveryDelay(-1));

    retries.onException(Exception.class).onWhen(KafkaDelivery::isPermanent).maximumRedeliveries(0);
  }

  @Override
  public void configure() {
    from(DEAD_LETTER)
        .routeId("dead-letter-indexing-event")
        .errorHandler(noErrorHandler())
        .process(kafka::publishDeadLetter)
        .process(KafkaDelivery::commit);
  }
}
