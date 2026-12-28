package io.github.systemsdesignchallenger.urlshortener.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.systemsdesignchallenger.urlshortener.domain.CodeGenerator;
import io.github.systemsdesignchallenger.urlshortener.domain.DestinationUrl;
import io.github.systemsdesignchallenger.urlshortener.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.urlshortener.domain.KeysetCursor;
import io.github.systemsdesignchallenger.urlshortener.domain.Link;
import io.github.systemsdesignchallenger.urlshortener.domain.LinkStatus;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import io.github.systemsdesignchallenger.urlshortener.domain.ShortCode;
import io.github.systemsdesignchallenger.urlshortener.domain.UrlShortenerException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LinkServiceTest {
  private static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
  private static final OwnerId OWNER_A = OwnerId.parse("owner-a");
  private static final OwnerId OWNER_B = OwnerId.parse("owner-b");

  private MutableClock clock;
  private MemoryStore store;
  private MemoryCache cache;
  private SequenceGenerator generator;
  private LinkService service;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(NOW);
    store = new MemoryStore();
    cache = new MemoryCache();
    generator = new SequenceGenerator("AAAAAAAA", "BBBBBBBB", "CCCCCCCC");
    service = newService(generator, new AllowAllLimiter());
  }

  @Test
  void retriesWhenAGeneratedCodeCollides() {
    store.insert(Link.create(
        OWNER_B,
        ShortCode.parse("AAAAAAAA"),
        DestinationUrl.parse("https://example.com/taken"),
        NOW,
        null));
    LinkView created = service.create(OWNER_A, "https://example.com/new", null, null, null);
    assertEquals("BBBBBBBB", created.code());
  }

  @Test
  void duplicateAliasIsRejected() {
    service.create(OWNER_A, "https://example.com/a", "launch", null, null);
    UrlShortenerException ex = assertThrows(
        UrlShortenerException.class,
        () -> service.create(OWNER_B, "https://example.com/b", "launch", null, null));
    assertEquals(UrlShortenerException.Kind.ALIAS_TAKEN, ex.kind());
  }

  @Test
  void expiryUsesTheInjectedClock() {
    service.create(OWNER_A, "https://example.com/a", "timed", NOW.plusSeconds(30), null);
    assertTrue(service.resolve("timed") instanceof RedirectDecision.Found);
    clock.set(NOW.plusSeconds(30));
    assertTrue(service.resolve("timed") instanceof RedirectDecision.Gone);
  }

  @Test
  void ownerCannotListOrRetireAnotherOwnersLink() {
    service.create(OWNER_A, "https://example.com/a", "mine", null, null);
    assertTrue(service.list(OWNER_B, null, 20).items().isEmpty());
    UrlShortenerException ex = assertThrows(UrlShortenerException.class, () -> service.retire(OWNER_B, "mine"));
    assertEquals(UrlShortenerException.Kind.NOT_FOUND, ex.kind());
    assertTrue(service.resolve("mine") instanceof RedirectDecision.Found);
  }

  @Test
  void retireInvalidatesTheCache() {
    service.create(OWNER_A, "https://example.com/a", "gone", null, null);
    assertTrue(service.resolve("gone") instanceof RedirectDecision.Found);
    assertTrue(cache.values.containsKey("gone"));
    service.retire(OWNER_A, "gone");
    assertTrue(cache.values.get("gone") == null);
    assertTrue(service.resolve("gone") instanceof RedirectDecision.Gone);
  }

  @Test
  void updateInvalidatesTheCacheAndRequiresTheCurrentVersion() {
    LinkView created = service.create(OWNER_A, "https://example.com/a", "edit", null, null);
    service.resolve("edit");
    LinkView updated = service.update(OWNER_A, "edit", "https://example.com/b", null, false, created.version());
    assertEquals("https://example.com/b", updated.destination());
    assertTrue(cache.values.get("edit") == null);
    RedirectDecision.Found found = (RedirectDecision.Found) service.resolve("edit");
    assertEquals("https://example.com/b", found.destination());
    UrlShortenerException conflict = assertThrows(
        UrlShortenerException.class,
        () -> service.update(OWNER_A, "edit", "https://example.com/c", null, false, created.version()));
    assertEquals(UrlShortenerException.Kind.VERSION_CONFLICT, conflict.kind());
  }

  @Test
  void redisOutageFallsBackToTheDatabase() {
    service.create(OWNER_A, "https://example.com/a", "fallback", null, null);
    cache.down = true;
    RedirectDecision.Found found = (RedirectDecision.Found) service.resolve("fallback");
    assertEquals("database", found.source());
    assertEquals("https://example.com/a", found.destination());
  }

  @Test
  void secondResolveCanBeServedFromCache() {
    service.create(OWNER_A, "https://example.com/a", "cached", null, null);
    RedirectDecision.Found first = (RedirectDecision.Found) service.resolve("cached");
    RedirectDecision.Found second = (RedirectDecision.Found) service.resolve("cached");
    assertEquals("database", first.source());
    assertEquals("cache", second.source());
  }

  @Test
  void keysetPageDoesNotRepeatThePreviousRow() {
    clock.set(NOW);
    service.create(OWNER_A, "https://example.com/1", "pageone", null, null);
    clock.set(NOW.plusSeconds(1));
    service.create(OWNER_A, "https://example.com/2", "pagetwo", null, null);
    clock.set(NOW.plusSeconds(2));
    service.create(OWNER_A, "https://example.com/3", "pagethree", null, null);
    LinkPage first = service.list(OWNER_A, null, 2);
    assertEquals(2, first.items().size());
    LinkPage second = service.list(OWNER_A, first.nextCursor(), 2);
    assertEquals(1, second.items().size());
    assertEquals("pageone", second.items().get(0).code());
  }

  @Test
  void idempotentReplayReturnsTheSameCodeAndRejectsAChangedBody() {
    LinkView first = service.create(OWNER_A, "https://example.com/a", "same", null, "replay-01");
    LinkView second = service.create(OWNER_A, "https://example.com/a", "same", null, "replay-01");
    assertEquals(first.code(), second.code());
    UrlShortenerException ex = assertThrows(
        UrlShortenerException.class,
        () -> service.create(OWNER_A, "https://example.com/other", "same", null, "replay-01"));
    assertEquals(UrlShortenerException.Kind.IDEMPOTENCY_CONFLICT, ex.kind());
  }

  @Test
  void rateLimitUsesTheClock() {
    LinkService limited = newService(generator, new OneShotLimiter());
    limited.create(OWNER_A, "https://example.com/a", "first", null, null);
    UrlShortenerException ex = assertThrows(
        UrlShortenerException.class,
        () -> limited.create(OWNER_A, "https://example.com/b", "second", null, null));
    assertEquals(UrlShortenerException.Kind.RATE_LIMITED, ex.kind());
  }

  @Test
  void simultaneousAliasCreateLetsOneWriterWin() throws Exception {
    store.armRace();
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    try {
      Future<String> first = pool.submit(() -> createAfter(start, OWNER_A));
      Future<String> second = pool.submit(() -> createAfter(start, OWNER_B));
      start.countDown();
      String left = first.get(2, TimeUnit.SECONDS);
      String right = second.get(2, TimeUnit.SECONDS);
      assertEquals(1, List.of(left, right).stream().filter("created"::equals).count());
      assertEquals(1, List.of(left, right).stream().filter("conflict"::equals).count());
    } finally {
      pool.shutdownNow();
    }
  }

  private String createAfter(CountDownLatch start, OwnerId owner) throws InterruptedException {
    start.await(2, TimeUnit.SECONDS);
    try {
      service.create(owner, "https://example.com/" + owner.value(), "race", null, null);
      return "created";
    } catch (UrlShortenerException ex) {
      if (ex.kind() == UrlShortenerException.Kind.ALIAS_TAKEN) {
        return "conflict";
      }
      throw ex;
    }
  }

  private LinkService newService(CodeGenerator codes, CreationRateLimiter limiter) {
    return new LinkService(
        store,
        cache,
        codes,
        limiter,
        new UnitOfWork() {
          @Override
          public <T> T call(java.util.function.Supplier<T> work) {
            return work.get();
          }
        },
        clock,
        new NoopMetrics(),
        5,
        "http://127.0.0.1:8080",
        Duration.ofSeconds(30),
        Duration.ofSeconds(2));
  }

  private static final class MutableClock extends Clock {
    private Instant instant;

    private MutableClock(Instant instant) {
      this.instant = instant;
    }

    void set(Instant instant) {
      this.instant = instant;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }

  private static final class SequenceGenerator implements CodeGenerator {
    private final List<String> codes;
    private final AtomicInteger index = new AtomicInteger();

    private SequenceGenerator(String... codes) {
      this.codes = List.of(codes);
    }

    @Override
    public String next() {
      return codes.get(Math.min(index.getAndIncrement(), codes.size() - 1));
    }
  }

  private static final class AllowAllLimiter implements CreationRateLimiter {
    @Override
    public Decision tryAcquire(OwnerId owner, Instant now) {
      return new Decision(true, Duration.ZERO);
    }
  }

  private static final class OneShotLimiter implements CreationRateLimiter {
    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public Decision tryAcquire(OwnerId owner, Instant now) {
      if (calls.getAndIncrement() == 0) {
        return new Decision(true, Duration.ZERO);
      }
      return new Decision(false, Duration.ofSeconds(1));
    }
  }

  private static final class NoopMetrics implements ShortenerMetrics {
    @Override
    public void created(String result) {}

    @Override
    public void redirected(String source) {}

    @Override
    public void cacheFallback() {}
  }

  private static final class MemoryCache implements RedirectCache {
    private final Map<String, String> values = new ConcurrentHashMap<>();
    private volatile boolean down;

    @Override
    public CacheLookup get(String code) {
      failIfDown();
      String raw = values.get(code);
      if (raw == null) {
        return new CacheLookup.Miss();
      }
      if ("NEG".equals(raw)) {
        return new CacheLookup.Negative();
      }
      String[] parts = raw.split("\n", 5);
      Instant expires = "-".equals(parts[3]) ? null : Instant.parse(parts[3]);
      return new CacheLookup.Hit(new CachedRedirect(LinkStatus.valueOf(parts[1]), Long.parseLong(parts[2]), expires, parts[4]));
    }

    @Override
    public void put(String code, CachedRedirect value, Duration ttl) {
      failIfDown();
      String expiry = value.expiresAt() == null ? "-" : value.expiresAt().toString();
      values.put(code, "v1\n" + value.status() + "\n" + value.version() + "\n" + expiry + "\n" + value.destination());
    }

    @Override
    public void putNegative(String code, Duration ttl) {
      failIfDown();
      values.put(code, "NEG");
    }

    @Override
    public void evict(String code) {
      failIfDown();
      values.remove(code);
    }

    private void failIfDown() {
      if (down) {
        throw new CacheUnavailableException(new IllegalStateException("down"));
      }
    }
  }

  private static final class MemoryStore implements LinkStore {
    private final Map<String, Link> links = new ConcurrentHashMap<>();
    private final Map<String, IdempotencyRecord> idempotency = new ConcurrentHashMap<>();
    private CountDownLatch arrivals;
    private CountDownLatch release;

    void armRace() {
      arrivals = new CountDownLatch(2);
      release = new CountDownLatch(1);
    }

    @Override
    public void insert(Link link) {
      if (arrivals != null) {
        arrivals.countDown();
        try {
          if (!arrivals.await(2, TimeUnit.SECONDS)) {
            throw new IllegalStateException("race did not start");
          }
        } catch (InterruptedException ex) {
          Thread.currentThread().interrupt();
          throw new IllegalStateException(ex);
        }
      }
      synchronized (this) {
        if (links.containsKey(link.code().value())) {
          throw new UrlShortenerException(UrlShortenerException.Kind.DUPLICATE_CODE, "duplicate");
        }
        links.put(link.code().value(), link);
      }
    }

    @Override
    public Optional<Link> findByCode(String code) {
      return Optional.ofNullable(links.get(code));
    }

    @Override
    public Optional<Link> findOwned(OwnerId owner, String code) {
      return findByCode(code).filter(link -> link.ownedBy(owner));
    }

    @Override
    public List<Link> listOwned(OwnerId owner, KeysetCursor after, int limit) {
      List<Link> rows = new ArrayList<>();
      for (Link link : links.values()) {
        if (!link.ownedBy(owner)) {
          continue;
        }
        if (after != null && !before(link, after)) {
          continue;
        }
        rows.add(link);
      }
      rows.sort(Comparator.comparing(Link::createdAt).reversed().thenComparing(link -> link.code().value(), Comparator.reverseOrder()));
      return rows.subList(0, Math.min(limit, rows.size()));
    }

    private static boolean before(Link link, KeysetCursor after) {
      int time = link.createdAt().compareTo(after.createdAt());
      return time < 0 || (time == 0 && link.code().value().compareTo(after.code()) < 0);
    }

    @Override
    public boolean updateIfVersion(Link updated, long expectedVersion) {
      synchronized (this) {
        Link current = links.get(updated.code().value());
        if (current == null || current.version() != expectedVersion || current.status() != LinkStatus.ACTIVE) {
          return false;
        }
        links.put(updated.code().value(), updated);
        return true;
      }
    }

    @Override
    public boolean retireIfActive(OwnerId owner, String code, Instant now) {
      synchronized (this) {
        Link current = links.get(code);
        if (current == null || !current.ownedBy(owner) || current.status() != LinkStatus.ACTIVE) {
          return false;
        }
        links.put(code, current.retire(now));
        return true;
      }
    }

    @Override
    public void insertIdempotency(OwnerId owner, IdempotencyKey key, String fingerprint, String code, Instant now) {
      String id = owner.value() + ":" + key.value();
      if (idempotency.putIfAbsent(id, new IdempotencyRecord(fingerprint, code)) != null) {
        throw new UrlShortenerException(UrlShortenerException.Kind.DUPLICATE_IDEMPOTENCY, "duplicate");
      }
    }

    @Override
    public Optional<IdempotencyRecord> findIdempotency(OwnerId owner, IdempotencyKey key) {
      return Optional.ofNullable(idempotency.get(owner.value() + ":" + key.value()));
    }
  }
}
