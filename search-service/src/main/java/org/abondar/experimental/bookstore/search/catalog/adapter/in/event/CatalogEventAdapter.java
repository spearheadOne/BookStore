package org.abondar.experimental.bookstore.search.catalog.adapter.in.event;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.adapter.in.event.BaseEventAdapter;
import org.abondar.experimental.bookstore.search.catalog.application.domain.CatalogDocument;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.DeleteCatalogUseCase;
import org.abondar.experimental.bookstore.search.catalog.application.port.in.UpsertCatalogUseCase;
import org.apache.avro.generic.GenericRecord;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CatalogEventAdapter extends BaseEventAdapter {

  private final UpsertCatalogUseCase upsertCatalogUseCase;

  private final DeleteCatalogUseCase deleteCatalogUseCase;

  private final CatalogDecoder catalogDecoder;

  public GenericRecord decode(byte[] payload) throws IOException {
    return decodeEvent(payload, catalogDecoder);
  }

  public void upsert(GenericRecord record) {
    var document =
        new CatalogDocument(record.get("catalogId").toString(), record.get("name").toString());
    upsertCatalogUseCase.upsertCatalog(document);
  }

  public void delete(GenericRecord record) {
    deleteCatalogUseCase.deleteCatalog(record.get("catalogId").toString());
  }
}
