package org.abondar.experimental.bookstore.search.book.model;

public record BookContentDocument(
    String bookId, String format, String originalFilename, String content) {}
