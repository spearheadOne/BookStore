package org.abondar.experimental.bookstore.search.book.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.content.BookContentService;
import org.abondar.experimental.bookstore.search.book.service.BookEventService;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.abondar.experimental.bookstore.search.route.AvroEventDecoder;
import org.abondar.experimental.bookstore.search.route.KafkaDelivery;
import org.abondar.experimental.bookstore.search.route.KafkaRecoveryRoutes;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookEventRoutes extends RouteBuilder {
  private static final String BOOK_EVENTS = "direct:applyBookEvent";

  private final TopicProperties topics;
  private final BookEventService bookEventService;
  private final BookContentService content;
  private final KafkaDelivery kafka;

  @Override
  public void configure() {
    from(kafka.consumerEndpoint(topics.bookTopic()))
        .routeId("consume-book-events")
        .errorHandler(noErrorHandler())
        .to(BOOK_EVENTS)
        .process(KafkaDelivery::commit);

    from(BOOK_EVENTS)
        .routeId("index-book-events")
        .routeConfigurationId(KafkaRecoveryRoutes.INDEXING_RETRIES)
        .process(BookEventMapper.DECODER)
        .choice()
        .when(AvroEventDecoder.eventIs("BookMetadataUpserted"))
        .process(
            exchange -> bookEventService.upsertBookMetadata(BookEventMapper.bookMetadata(exchange)))
        .when(AvroEventDecoder.eventIs("BookContentAvailable"))
        .process(exchange -> content.upsertBookContent(BookEventMapper.bookContent(exchange)))
        .when(AvroEventDecoder.eventIs("BookDeleted"))
        .process(exchange -> bookEventService.deleteBook(BookEventMapper.bookId(exchange)))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported book event")
        .end();
  }
}
