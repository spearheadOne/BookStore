package org.abondar.experimental.bookstore.search.catalog;

import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.BookIndexService;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CatalogDeletionService {
  private final CatalogService catalogService;
  private final BookIndexService bookIndexService;

  public void deleteCatalog(String catalogId) {
    catalogService.deleteCatalog(catalogId);
    bookIndexService.unlinkCatalogId(catalogId);
  }
}
