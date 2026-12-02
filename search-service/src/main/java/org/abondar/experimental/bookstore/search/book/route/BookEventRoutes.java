package org.abondar.experimental.bookstore.search.book.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.BookIndexService;
import org.abondar.experimental.bookstore.search.book.content.BookContentService;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.abondar.experimental.bookstore.search.route.IndexingEvents;
import org.abondar.experimental.bookstore.search.route.KafkaDelivery;
import org.abondar.experimental.bookstore.search.route.KafkaRecoveryRoutes;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookEventRoutes extends RouteBuilder {
  private static final String BOOK_EVENTS = "direct:applyBookEvent";

  private final TopicProperties topics;
  private final BookIndexService bookIndexService;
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
        .process(IndexingEvents::decodeBook)
        .choice()
        .when(IndexingEvents.eventIs("BookMetadataUpserted"))
        .process(
            exchange -> bookIndexService.upsertBookMetadata(IndexingEvents.bookMetadata(exchange)))
        .when(IndexingEvents.eventIs("BookContentAvailable"))
        .process(exchange -> content.upsertBookContent(IndexingEvents.bookContent(exchange)))
        .when(IndexingEvents.eventIs("BookDeleted"))
        .process(exchange -> bookIndexService.deleteBook(IndexingEvents.id(exchange, "bookId")))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported book event")
        .end();
  }
}
