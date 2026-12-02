package org.abondar.experimental.bookstore.search.book.query;

public record BookSearchMetadataQuery(
    String bookId, String isbn, String catalogId, String q, int limit) {}
