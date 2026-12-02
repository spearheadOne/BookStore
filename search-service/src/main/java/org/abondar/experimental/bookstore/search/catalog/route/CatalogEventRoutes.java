package org.abondar.experimental.bookstore.search.catalog.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.catalog.CatalogDeletionService;
import org.abondar.experimental.bookstore.search.catalog.CatalogService;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.abondar.experimental.bookstore.search.route.IndexingEvents;
import org.abondar.experimental.bookstore.search.route.KafkaDelivery;
import org.abondar.experimental.bookstore.search.route.KafkaRecoveryRoutes;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CatalogEventRoutes extends RouteBuilder {
  private static final String CATALOG_EVENTS = "direct:applyCatalogEvent";

  private final TopicProperties topics;
  private final CatalogService catalogService;
  private final CatalogDeletionService catalogDeletion;
  private final KafkaDelivery kafka;

  @Override
  public void configure() {
    from(kafka.consumerEndpoint(topics.catalogTopic()))
        .routeId("consume-catalog-events")
        .errorHandler(noErrorHandler())
        .to(CATALOG_EVENTS)
        .process(KafkaDelivery::commit);

    from(CATALOG_EVENTS)
        .routeId("index-catalog-events")
        .routeConfigurationId(KafkaRecoveryRoutes.INDEXING_RETRIES)
        .process(IndexingEvents::decodeCatalog)
        .choice()
        .when(IndexingEvents.eventIs("CatalogUpserted"))
        .process(
            exchange ->
                catalogService.upsertCatalog(
                    IndexingEvents.id(exchange, "catalogId"), IndexingEvents.catalogName(exchange)))
        .when(IndexingEvents.eventIs("CatalogDeleted"))
        .process(
            exchange -> catalogDeletion.deleteCatalog(IndexingEvents.id(exchange, "catalogId")))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported catalog event")
        .end();
  }
}
