package io.github.systemsdesignchallenger.urlshortener.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  private static final Instant NOW = Instant.parse("2026-06-01T00:00:00Z");

  @Test
  void acceptsHttpDestinationAndRejectsUnsafeSchemes() {
    DestinationUrl url = DestinationUrl.parse("https://example.com/docs");
    assertEquals("example.com", url.host());
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("javascript:alert(1)"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("data:text/html,hi"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("file:///etc/passwd"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("https://user:pass@example.com/a"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("https://example.com/\r\nX"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("https://example.com/a b"));
    assertThrows(UrlShortenerException.class, () -> DestinationUrl.parse("https://example.com/" + "a".repeat(2048)));
  }

  @Test
  void rejectsMaliciousAliasesAndReservedNames() {
    assertEquals("docs-1", Alias.parse("docs-1").value());
    assertThrows(UrlShortenerException.class, () -> Alias.parse("../x"));
    assertThrows(UrlShortenerException.class, () -> Alias.parse("a/b"));
    assertThrows(UrlShortenerException.class, () -> Alias.parse("ab"));
    assertThrows(UrlShortenerException.class, () -> Alias.parse("actuator"));
    assertThrows(UrlShortenerException.class, () -> Alias.parse("has space"));
  }

  @Test
  void expiryAndRetirementMakeALinkGone() {
    Link link = Link.create(
        OwnerId.parse("owner-a"),
        ShortCode.parse("Ab12Cd34"),
        DestinationUrl.parse("https://example.com/a"),
        NOW,
        NOW.plusSeconds(60));
    assertEquals(Link.Outcome.FOUND, link.outcome(NOW.plusSeconds(59)));
    assertEquals(Link.Outcome.GONE, link.outcome(NOW.plusSeconds(60)));
    assertEquals(Link.Outcome.GONE, link.retire(NOW.plusSeconds(1)).outcome(NOW.plusSeconds(1)));
  }

  @Test
  void cacheTtlNeverOutlivesExpiryOrTheConfiguredMaximum() {
    assertEquals(Duration.ofSeconds(30), CacheTtlPolicy.positiveTtl(null, NOW, Duration.ofSeconds(30)));
    assertEquals(
        Duration.ofSeconds(5),
        CacheTtlPolicy.positiveTtl(NOW.plusSeconds(5), NOW, Duration.ofSeconds(30)));
    assertEquals(Duration.ZERO, CacheTtlPolicy.positiveTtl(NOW, NOW, Duration.ofSeconds(30)));
  }

  @Test
  void tokenBucketRefillsFromTheInjectedInstant() {
    TokenBucket bucket = new TokenBucket(1, 1.0d, NOW);
    assertTrue(bucket.tryAcquire(NOW));
    assertFalse(bucket.tryAcquire(NOW));
    assertTrue(bucket.retryAfter(NOW).toMillis() >= 1);
    assertTrue(bucket.tryAcquire(NOW.plusSeconds(1)));
  }

  @Test
  void cursorRoundTripAndRejectsGarbage() {
    KeysetCursor cursor = new KeysetCursor(NOW, "Ab12Cd34");
    assertEquals(cursor, KeysetCursor.decode(cursor.encode()));
    assertThrows(UrlShortenerException.class, () -> KeysetCursor.decode("%%%"));
  }

  @Test
  void generatedCodesUseBase62AndStableLength() {
    SecureRandomBase62CodeGenerator generator = new SecureRandomBase62CodeGenerator(8);
    String code = generator.next();
    assertEquals(8, code.length());
    assertTrue(code.chars().allMatch(ch -> SecureRandomBase62CodeGenerator.ALPHABET.indexOf(ch) >= 0));
    assertFalse(ShortCode.isWellFormed("bad code"));
  }

  @Test
  void fingerprintChangesWhenTheDestinationChanges() {
    DestinationUrl first = DestinationUrl.parse("https://example.com/a");
    DestinationUrl second = DestinationUrl.parse("https://example.com/b");
    assertFalse(RequestFingerprint.of(first, null, null).equals(RequestFingerprint.of(second, null, null)));
    assertEquals(64, RequestFingerprint.of(first, Alias.parse("docs"), NOW).length());
  }

  @Test
  void idempotencyKeyAndOwnerRejectUnsafeValues() {
    assertEquals("create-01", IdempotencyKey.parse("create-01").value());
    assertThrows(UrlShortenerException.class, () -> IdempotencyKey.parse("short"));
    assertThrows(UrlShortenerException.class, () -> OwnerId.parse("Owner A"));
  }
}
