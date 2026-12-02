package org.abondar.experimental.bookstore.search.config;

import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

@Configuration(proxyBeanMethods = false)
public class KafkaConfig {

  @Bean
  public DeadLetterPublishingRecoverer indexingDeadLetters(
      KafkaTemplate<String, byte[]> kafkaTemplate, TopicProperties topicProperties) {
    var recoverer =
        new DeadLetterPublishingRecoverer(
            kafkaTemplate,
            (record, _) ->
                new TopicPartition(
                    record.topic() + topicProperties.dltPrefix(), record.partition()));
    recoverer.setFailIfSendResultIsError(true);

    return recoverer;
  }
}
