package io.github.systemsdesignchallenger.urlshortener.application;

import io.github.systemsdesignchallenger.urlshortener.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.urlshortener.domain.KeysetCursor;
import io.github.systemsdesignchallenger.urlshortener.domain.Link;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface LinkStore {
  void insert(Link link);

  Optional<Link> findByCode(String code);

  Optional<Link> findOwned(OwnerId owner, String code);

  List<Link> listOwned(OwnerId owner, KeysetCursor after, int limit);

  boolean updateIfVersion(Link updated, long expectedVersion);

  boolean retireIfActive(OwnerId owner, String code, Instant now);

  void insertIdempotency(OwnerId owner, IdempotencyKey key, String fingerprint, String code, Instant now);

  Optional<IdempotencyRecord> findIdempotency(OwnerId owner, IdempotencyKey key);

  record IdempotencyRecord(String fingerprint, String code) {}
}
