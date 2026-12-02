package org.abondar.experimental.bookstore.search.catalog;

public record CatalogSearchQuery(String catalogId, String name, int limit) {}
