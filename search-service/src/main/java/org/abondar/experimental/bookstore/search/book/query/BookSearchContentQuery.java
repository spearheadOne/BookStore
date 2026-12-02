package org.abondar.experimental.bookstore.search.book.query;

public record BookSearchContentQuery(
    String bookId, String format, String originalFilename, String q, int limit) {}
