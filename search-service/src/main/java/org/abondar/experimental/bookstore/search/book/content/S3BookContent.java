package org.abondar.experimental.bookstore.search.book.content;

import java.io.InputStream;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.abondar.experimental.bookstore.search.book.exception.BookMetadataEventException;
import org.abondar.experimental.bookstore.search.book.model.BookContent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;

@Slf4j
@Component
public class S3BookContent {

  private final S3Client s3Client;

  private final String bucketName;

  public S3BookContent(S3Client s3Client, @Value("${s3.bucket}") String bucketName) {
    this.s3Client = s3Client;
    this.bucketName = bucketName;
  }

  public InputStream downloadBookContent(BookContent bookContent) {
    try {
      var stream =
          s3Client.getObject(request -> request.bucket(bucketName).key(bookContent.storageKey()));
      var response = stream.response();
      var metadataMatches =
          Objects.equals(bookContent.sizeBytes(), response.contentLength())
              && Objects.equals(bookContent.contentType(), response.contentType());
      log.info(
          "Book content download opened bookId={} format={} bucket={} key={}"
              + " eventSizeBytes={} objectSizeBytes={} eventContentType={}"
              + " objectContentType={} metadataMatches={}",
          bookContent.bookId(),
          bookContent.format(),
          bucketName,
          bookContent.storageKey(),
          bookContent.sizeBytes(),
          response.contentLength(),
          bookContent.contentType(),
          response.contentType(),
          metadataMatches);
      return stream;
    } catch (SdkException exception) {
      log.warn(
          "Book content download failed bookId={} format={} bucket={} key={} errorType={}",
          bookContent.bookId(),
          bookContent.format(),
          bucketName,
          bookContent.storageKey(),
          exception.getClass().getSimpleName());
      throw new BookMetadataEventException(
          "Book content download failed for " + bookContent.bookId(), exception);
    }
  }
}
