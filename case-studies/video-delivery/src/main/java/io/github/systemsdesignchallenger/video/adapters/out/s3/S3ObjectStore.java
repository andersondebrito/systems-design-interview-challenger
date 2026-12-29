package io.github.systemsdesignchallenger.video.adapters.out.s3;

import io.github.systemsdesignchallenger.video.application.ObjectHead;
import io.github.systemsdesignchallenger.video.application.ObjectStore;
import io.github.systemsdesignchallenger.video.application.SignedUrl;
import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import io.github.systemsdesignchallenger.video.domain.VideoException;
import java.time.Clock;
import java.time.Duration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

public final class S3ObjectStore implements ObjectStore {
  private final S3Client client;
  private final S3Presigner presigner;
  private final String bucket;
  private final Clock clock;

  public S3ObjectStore(S3Client client, S3Presigner presigner, String bucket, Clock clock) {
    this.client = client;
    this.presigner = presigner;
    this.bucket = bucket;
    this.clock = clock;
  }

  @Override
  public void ensureBucket() {
    try {
      client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
    } catch (NoSuchBucketException ex) {
      client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
    } catch (S3Exception ex) {
      if (ex.statusCode() == 404) {
        client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        return;
      }
      throw unavailable(ex);
    }
  }

  @Override
  public boolean ping() {
    try {
      client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
      return true;
    } catch (RuntimeException ex) {
      return false;
    }
  }

  @Override
  public SignedUrl presignPut(ObjectKey key, String contentType, Duration ttl) {
    var presigned = presigner.presignPutObject(PutObjectPresignRequest.builder()
        .signatureDuration(ttl)
        .putObjectRequest(PutObjectRequest.builder()
            .bucket(bucket)
            .key(key.value())
            .contentType(contentType)
            .build())
        .build());
    return new SignedUrl(presigned.url().toString(), clock.instant().plus(ttl));
  }

  @Override
  public SignedUrl presignGet(ObjectKey key, Duration ttl) {
    var presigned = presigner.presignGetObject(GetObjectPresignRequest.builder()
        .signatureDuration(ttl)
        .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(key.value()).build())
        .build());
    return new SignedUrl(presigned.url().toString(), clock.instant().plus(ttl));
  }

  @Override
  public ObjectHead head(ObjectKey key) {
    try {
      HeadObjectResponse head = client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key.value()).build());
      byte[] prefix = client.getObjectAsBytes(GetObjectRequest.builder()
              .bucket(bucket)
              .key(key.value())
              .range("bytes=0-31")
              .build())
          .asByteArray();
      String contentType = head.contentType() == null ? "" : head.contentType();
      return new ObjectHead(key.value(), head.contentLength(), contentType, prefix);
    } catch (NoSuchKeyException ex) {
      throw new VideoException(VideoException.Kind.CONFLICT, "Uploaded object is missing");
    } catch (S3Exception ex) {
      if (ex.statusCode() == 404) {
        throw new VideoException(VideoException.Kind.CONFLICT, "Uploaded object is missing");
      }
      throw unavailable(ex);
    }
  }

  @Override
  public void put(ObjectKey key, byte[] body, String contentType) {
    try {
      client.putObject(
          PutObjectRequest.builder().bucket(bucket).key(key.value()).contentType(contentType).build(),
          RequestBody.fromBytes(body));
    } catch (RuntimeException ex) {
      throw unavailable(ex);
    }
  }

  @Override
  public void delete(ObjectKey key) {
    try {
      client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key.value()).build());
    } catch (RuntimeException ex) {
      throw unavailable(ex);
    }
  }

  private static VideoException unavailable(Exception ex) {
    return new VideoException(VideoException.Kind.UNAVAILABLE, "Object store is unavailable");
  }
}
