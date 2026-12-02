package org.abondar.experimental.bookstore.search.book.service;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.abondar.experimental.bookstore.search.book.exception.BookSearchException;
import org.abondar.experimental.bookstore.search.book.model.BookContentDocument;
import org.abondar.experimental.bookstore.search.book.model.BookMetadataDocument;
import org.abondar.experimental.bookstore.search.book.query.BookSearchContentQuery;
import org.abondar.experimental.bookstore.search.book.query.BookSearchMetadataQuery;
import org.abondar.experimental.bookstore.search.config.OpenSearchProperties;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.OpenSearchException;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.search.Hit;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BookSearchService {

  private final OpenSearchProperties properties;
  private final OpenSearchClient client;

  public List<BookMetadataDocument> searchBookMetadata(BookSearchMetadataQuery query) {
    try {
      var metadataQuery = buildMetadataQuery(query);
      var response =
          client.search(
              request ->
                  request
                      .index(properties.bookMetadataIndex())
                      .query(metadataQuery)
                      .size(query.limit()),
              BookMetadataDocument.class);
      return response.hits().hits().stream().map(Hit::source).filter(Objects::nonNull).toList();
    } catch (IOException | OpenSearchException ex) {
      throw new BookSearchException(
          "Error finding books in index: " + properties.bookMetadataIndex(), ex);
    }
  }

  public List<BookMetadataDocument> searchBookContent(BookSearchContentQuery query) {
    try {
      var contentQuery = buildContentQuery(query);
      var contentResponse =
          client.search(
              request ->
                  request
                      .index(properties.bookContentIndex())
                      .query(contentQuery)
                      .size(query.limit())
                      .source(source -> source.filter(filter -> filter.includes("bookId"))),
              BookContentDocument.class);
      var bookIds =
          contentResponse.hits().hits().stream()
              .map(Hit::source)
              .filter(Objects::nonNull)
              .map(BookContentDocument::bookId)
              .filter(Objects::nonNull)
              .distinct()
              .toList();
      if (bookIds.isEmpty()) {
        return List.of();
      }

      var metadataQuery = buildBookIdsQuery(bookIds);
      var metadataResponse =
          client.search(
              request ->
                  request
                      .index(properties.bookMetadataIndex())
                      .query(metadataQuery)
                      .size(query.limit()),
              BookMetadataDocument.class);
      return metadataResponse.hits().hits().stream()
          .map(Hit::source)
          .filter(Objects::nonNull)
          .toList();
    } catch (IOException | OpenSearchException ex) {
      throw new BookSearchException("Error finding book metadata by content", ex);
    }
  }

  private Query buildContentQuery(BookSearchContentQuery query) {
    var boolQuery = new BoolQuery.Builder();

    if (query.bookId() != null) {
      boolQuery.filter(q -> q.term(t -> t.field("bookId").value(FieldValue.of(query.bookId()))));
    }

    if (query.format() != null) {
      boolQuery.filter(q -> q.term(t -> t.field("format").value(FieldValue.of(query.format()))));
    }

    if (query.originalFilename() != null) {
      boolQuery.filter(
          q ->
              q.term(
                  t ->
                      t.field("originalFilename.keyword")
                          .value(FieldValue.of(query.originalFilename()))));
    }

    if (query.q() != null) {
      boolQuery.must(q -> q.match(m -> m.field("content").query(FieldValue.of(query.q()))));
    }

    return Query.of(q -> q.bool(boolQuery.build()));
  }

  private Query buildBookIdsQuery(List<String> bookIds) {
    return Query.of(
        q ->
            q.terms(
                t ->
                    t.field("bookId")
                        .terms(
                            values ->
                                values.value(bookIds.stream().map(FieldValue::of).toList()))));
  }

  private Query buildMetadataQuery(BookSearchMetadataQuery query) {
    var boolQuery = new BoolQuery.Builder();

    if (query.bookId() != null) {
      boolQuery.filter(q -> q.term(t -> t.field("bookId").value(FieldValue.of(query.bookId()))));
    }

    if (query.isbn() != null) {
      boolQuery.filter(q -> q.term(t -> t.field("isbn").value(FieldValue.of(query.isbn()))));
    }

    if (query.catalogId() != null) {
      boolQuery.filter(
          q -> q.term(t -> t.field("catalogId").value(FieldValue.of(query.catalogId()))));
    }

    if (query.q() != null) {
      boolQuery.must(q -> q.multiMatch(m -> m.fields("title", "description").query(query.q())));
    }

    return Query.of(q -> q.bool(boolQuery.build()));
  }
}
