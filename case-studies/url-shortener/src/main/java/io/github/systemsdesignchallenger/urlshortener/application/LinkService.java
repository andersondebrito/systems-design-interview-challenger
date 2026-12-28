package io.github.systemsdesignchallenger.urlshortener.application;

import io.github.systemsdesignchallenger.urlshortener.domain.Alias;
import io.github.systemsdesignchallenger.urlshortener.domain.CacheTtlPolicy;
import io.github.systemsdesignchallenger.urlshortener.domain.CodeGenerator;
import io.github.systemsdesignchallenger.urlshortener.domain.DestinationUrl;
import io.github.systemsdesignchallenger.urlshortener.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.urlshortener.domain.KeysetCursor;
import io.github.systemsdesignchallenger.urlshortener.domain.Link;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import io.github.systemsdesignchallenger.urlshortener.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.urlshortener.domain.ReservedCodes;
import io.github.systemsdesignchallenger.urlshortener.domain.ShortCode;
import io.github.systemsdesignchallenger.urlshortener.domain.UrlShortenerException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LinkService {
  private static final Logger log = LoggerFactory.getLogger(LinkService.class);

  private final LinkStore store;
  private final RedirectCache cache;
  private final CodeGenerator generator;
  private final CreationRateLimiter rateLimiter;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ShortenerMetrics metrics;
  private final int codeRetries;
  private final String publicBaseUrl;
  private final Duration cacheMaxTtl;
  private final Duration negativeCacheTtl;

  public LinkService(
      LinkStore store,
      RedirectCache cache,
      CodeGenerator generator,
      CreationRateLimiter rateLimiter,
      UnitOfWork unitOfWork,
      Clock clock,
      ShortenerMetrics metrics,
      int codeRetries,
      String publicBaseUrl,
      Duration cacheMaxTtl,
      Duration negativeCacheTtl) {
    this.store = store;
    this.cache = cache;
    this.generator = generator;
    this.rateLimiter = rateLimiter;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.metrics = metrics;
    this.codeRetries = codeRetries;
    this.publicBaseUrl = publicBaseUrl;
    this.cacheMaxTtl = cacheMaxTtl;
    this.negativeCacheTtl = negativeCacheTtl;
  }

  public LinkView create(
      OwnerId owner, String destination, String alias, Instant expiresAt, String idempotencyKey) {
    DestinationUrl dest = DestinationUrl.parse(destination);
    Alias parsedAlias = alias == null || alias.isBlank() ? null : Alias.parse(alias);
    Instant now = clock.instant();
    if (expiresAt != null && !expiresAt.isAfter(now)) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "Expiry must be in the future");
    }
    String fingerprint = RequestFingerprint.of(dest, parsedAlias, expiresAt);
    IdempotencyKey key = idempotencyKey == null || idempotencyKey.isBlank() ? null : IdempotencyKey.parse(idempotencyKey);
    if (key != null) {
      Optional<LinkStore.IdempotencyRecord> existing = store.findIdempotency(owner, key);
      if (existing.isPresent()) {
        return replay(owner, existing.get(), fingerprint);
      }
    }
    CreationRateLimiter.Decision decision = rateLimiter.tryAcquire(owner, now);
    if (!decision.allowed()) {
      metrics.created("rate_limited");
      throw new UrlShortenerException(
          UrlShortenerException.Kind.RATE_LIMITED, "Creation rate limit exceeded", decision.retryAfter());
    }
    try {
      LinkView created = unitOfWork.call(() -> insertNew(owner, dest, parsedAlias, expiresAt, key, fingerprint, now));
      metrics.created("created");
      return created;
    } catch (UrlShortenerException ex) {
      if (key != null
          && (ex.kind() == UrlShortenerException.Kind.DUPLICATE_IDEMPOTENCY
              || ex.kind() == UrlShortenerException.Kind.ALIAS_TAKEN)) {
        Optional<LinkStore.IdempotencyRecord> existing = store.findIdempotency(owner, key);
        if (existing.isPresent()) {
          return replay(owner, existing.get(), fingerprint);
        }
      }
      if (ex.kind() == UrlShortenerException.Kind.ALIAS_TAKEN
          || ex.kind() == UrlShortenerException.Kind.IDEMPOTENCY_CONFLICT) {
        metrics.created("conflict");
      }
      throw ex;
    }
  }

  public RedirectDecision resolve(String rawCode) {
    if (!ShortCode.isWellFormed(rawCode) || ReservedCodes.isReserved(rawCode)) {
      return new RedirectDecision.Missing();
    }
    Instant now = clock.instant();
    try {
      RedirectCache.CacheLookup lookup = cache.get(rawCode);
      if (lookup instanceof RedirectCache.CacheLookup.Hit hit) {
        metrics.redirected("cache");
        return fromCached(rawCode, hit.value(), now, "cache");
      }
      if (lookup instanceof RedirectCache.CacheLookup.Negative) {
        metrics.redirected("cache");
        return new RedirectDecision.Missing();
      }
    } catch (CacheUnavailableException ex) {
      metrics.cacheFallback();
      log.warn("Redirect cache unavailable for code {}", rawCode);
    }
    Optional<Link> found = store.findByCode(rawCode);
    if (found.isEmpty()) {
      rememberNegative(rawCode);
      metrics.redirected("database");
      return new RedirectDecision.Missing();
    }
    Link link = found.get();
    remember(link, now);
    metrics.redirected("database");
    return fromLink(link, now, "database");
  }

  public LinkPage list(OwnerId owner, String cursor, int limit) {
    if (limit < 1 || limit > 100) {
      throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_REQUEST, "limit must be between 1 and 100");
    }
    KeysetCursor after = cursor == null || cursor.isBlank() ? null : KeysetCursor.decode(cursor);
    List<Link> rows = store.listOwned(owner, after, limit + 1);
    boolean more = rows.size() > limit;
    List<Link> page = more ? rows.subList(0, limit) : rows;
    List<LinkView> items = new ArrayList<>();
    for (Link link : page) {
      items.add(view(link));
    }
    String next = null;
    if (more) {
      Link last = page.get(page.size() - 1);
      next = new KeysetCursor(last.createdAt(), last.code().value()).encode();
    }
    return new LinkPage(List.copyOf(items), next);
  }

  public LinkView update(
      OwnerId owner, String code, String destination, Instant expiresAt, boolean expiryProvided, Long expectedVersion) {
    if (expectedVersion == null) {
      throw new UrlShortenerException(UrlShortenerException.Kind.PRECONDITION_REQUIRED, "If-Match version is required");
    }
    Link current = store.findOwned(owner, code).orElseThrow(this::notFound);
    Instant nextExpiry = expiryProvided ? expiresAt : current.expiresAt();
    Link updated = current.update(DestinationUrl.parse(destination), nextExpiry, clock.instant());
    boolean written = unitOfWork.call(() -> store.updateIfVersion(updated, expectedVersion));
    if (!written) {
      throw new UrlShortenerException(UrlShortenerException.Kind.VERSION_CONFLICT, "Link version does not match");
    }
    evict(code);
    return view(updated);
  }

  public void retire(OwnerId owner, String code) {
    Optional<Link> owned = store.findOwned(owner, code);
    if (owned.isEmpty()) {
      throw notFound();
    }
    if (owned.get().status() == io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus.RETIRED) {
      evict(code);
      return;
    }
    boolean retired = unitOfWork.call(() -> store.retireIfActive(owner, code, clock.instant()));
    if (!retired) {
      throw notFound();
    }
    evict(code);
  }

  private LinkView insertNew(
      OwnerId owner,
      DestinationUrl dest,
      Alias alias,
      Instant expiresAt,
      IdempotencyKey key,
      String fingerprint,
      Instant now) {
    if (key != null) {
      Optional<LinkStore.IdempotencyRecord> existing = store.findIdempotency(owner, key);
      if (existing.isPresent()) {
        return replay(owner, existing.get(), fingerprint);
      }
    }
    int attempts = alias == null ? codeRetries : 1;
    for (int attempt = 0; attempt < attempts; attempt++) {
      String code = alias == null ? generator.next() : alias.value();
      if (!ShortCode.isWellFormed(code) || ReservedCodes.isReserved(code)) {
        if (alias != null) {
          throw new UrlShortenerException(UrlShortenerException.Kind.INVALID_ALIAS, "Alias is reserved");
        }
        continue;
      }
      Link link = Link.create(owner, ShortCode.parse(code), dest, now, expiresAt);
      try {
        store.insert(link);
        if (key != null) {
          store.insertIdempotency(owner, key, fingerprint, code, now);
        }
        evict(code);
        log.info("Created link code={} owner={} host={}", code, owner.value(), dest.host());
        return view(link);
      } catch (UrlShortenerException ex) {
        if (ex.kind() == UrlShortenerException.Kind.DUPLICATE_CODE) {
          if (alias != null) {
            throw new UrlShortenerException(UrlShortenerException.Kind.ALIAS_TAKEN, "Alias is already used");
          }
          continue;
        }
        throw ex;
      }
    }
    throw new UrlShortenerException(UrlShortenerException.Kind.CODE_EXHAUSTED, "Could not allocate a unique short code");
  }

  private LinkView replay(OwnerId owner, LinkStore.IdempotencyRecord record, String fingerprint) {
    if (!record.fingerprint().equals(fingerprint)) {
      throw new UrlShortenerException(
          UrlShortenerException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different request");
    }
    Link link = store.findOwned(owner, record.code()).orElseThrow(this::notFound);
    return view(link);
  }

  private RedirectDecision fromCached(String code, RedirectCache.CachedRedirect cached, Instant now, String source) {
    if (cached.status() != io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus.ACTIVE) {
      return new RedirectDecision.Gone();
    }
    if (cached.expiresAt() != null && !cached.expiresAt().isAfter(now)) {
      evict(code);
      return new RedirectDecision.Gone();
    }
    try {
      DestinationUrl destination = DestinationUrl.parse(cached.destination());
      return new RedirectDecision.Found(destination.value(), source);
    } catch (UrlShortenerException ex) {
      evict(code);
      return new RedirectDecision.Gone();
    }
  }

  private RedirectDecision fromLink(Link link, Instant now, String source) {
    if (link.outcome(now) == Link.Outcome.GONE) {
      return new RedirectDecision.Gone();
    }
    return new RedirectDecision.Found(link.destination().value(), source);
  }

  private void remember(Link link, Instant now) {
    Duration ttl = CacheTtlPolicy.positiveTtl(link.expiresAt(), now, cacheMaxTtl);
    if (link.outcome(now) == Link.Outcome.GONE) {
      ttl = negativeCacheTtl;
    }
    if (ttl.isZero() || ttl.isNegative()) {
      return;
    }
    try {
      cache.put(
          link.code().value(),
          new RedirectCache.CachedRedirect(
              link.status(), link.version(), link.expiresAt(), link.destination().value()),
          ttl);
    } catch (CacheUnavailableException ex) {
      metrics.cacheFallback();
    }
  }

  private void rememberNegative(String code) {
    try {
      cache.putNegative(code, negativeCacheTtl);
    } catch (CacheUnavailableException ex) {
      metrics.cacheFallback();
    }
  }

  private void evict(String code) {
    try {
      cache.evict(code);
    } catch (CacheUnavailableException ex) {
      metrics.cacheFallback();
      log.warn("Redirect cache eviction failed for code {}", code);
    }
  }

  private LinkView view(Link link) {
    return new LinkView(
        link.code().value(),
        link.destination().value(),
        link.status(),
        link.version(),
        link.createdAt(),
        link.expiresAt(),
        publicBaseUrl + "/r/" + link.code().value());
  }

  private UrlShortenerException notFound() {
    return new UrlShortenerException(UrlShortenerException.Kind.NOT_FOUND, "Link was not found");
  }
}
