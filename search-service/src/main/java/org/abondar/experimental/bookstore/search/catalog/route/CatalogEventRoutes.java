package org.abondar.experimental.bookstore.search.catalog.route;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.catalog.service.CatalogEventService;
import org.abondar.experimental.bookstore.search.config.TopicProperties;
import org.abondar.experimental.bookstore.search.route.AvroEventDecoder;
import org.abondar.experimental.bookstore.search.route.KafkaDelivery;
import org.abondar.experimental.bookstore.search.route.KafkaRecoveryRoutes;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CatalogEventRoutes extends RouteBuilder {
  private static final String CATALOG_EVENTS = "direct:applyCatalogEvent";

  private final TopicProperties topics;
  private final CatalogEventService catalogEventService;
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
        .process(CatalogEventMapper.DECODER)
        .choice()
        .when(AvroEventDecoder.eventIs("CatalogUpserted"))
        .process(
            exchange -> {
              var catalog = CatalogEventMapper.catalog(exchange);
              catalogEventService.upsertCatalog(catalog.catalogId(), catalog.name());
            })
        .when(AvroEventDecoder.eventIs("CatalogDeleted"))
        .process(
            exchange -> catalogEventService.deleteCatalog(CatalogEventMapper.catalogId(exchange)))
        .otherwise()
        .throwException(IllegalArgumentException.class, "Unsupported catalog event")
        .end();
  }
}
