package io.github.systemsdesignchallenger.ratelimiter.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TokenBucketMathTest {
  private static final Policy POLICY = new Policy("demo", 5, 1_000L, 5, 120, FailMode.CLOSED);
  private static final long NOW = 1_000_000_000L;

  @Test
  void firstRequestStartsFullAndConsumesCost() {
    TokenBucketMath.Result result = TokenBucketMath.apply(null, POLICY, 1, NOW);
    assertTrue(result.decision().allowed());
    assertEquals(4, result.decision().remaining());
    assertEquals(0L, result.decision().retryAfterSeconds());
  }

  @Test
  void refillAddsTokensAfterElapsedTime() {
    TokenBucketMath.Result first = TokenBucketMath.apply(null, POLICY, 5, NOW);
    assertEquals(0, first.decision().remaining());
    TokenBucketMath.Result later = TokenBucketMath.apply(first.state(), POLICY, 1, NOW + 2_000_000L);
    assertTrue(later.decision().allowed());
    assertEquals(1, later.decision().remaining());
  }

  @Test
  void timeRegressionDoesNotMintTokens() {
    TokenBucketMath.Result emptied = TokenBucketMath.apply(null, POLICY, 5, NOW);
    TokenBucketMath.Result regressed = TokenBucketMath.apply(emptied.state(), POLICY, 1, NOW - 5_000_000L);
    assertFalse(regressed.decision().allowed());
    assertEquals(0, regressed.decision().remaining());
  }

  @Test
  void zeroAndOverCapacityCostsAreRejected() {
    assertThrows(RateLimitException.class, () -> TokenBucketMath.apply(null, POLICY, 0, NOW));
    assertThrows(RateLimitException.class, () -> TokenBucketMath.apply(null, POLICY, 6, NOW));
    TokenBucketMath.Result boundary = TokenBucketMath.apply(null, POLICY, 5, NOW);
    assertTrue(boundary.decision().allowed());
    assertEquals(0, boundary.decision().remaining());
  }

  @Test
  void retryTimeCoversTheMissingTokens() {
    TokenBucketMath.Result emptied = TokenBucketMath.apply(null, POLICY, 5, NOW);
    TokenBucketMath.Result denied = TokenBucketMath.apply(emptied.state(), POLICY, 2, NOW);
    assertFalse(denied.decision().allowed());
    assertEquals(2L, denied.decision().retryAfterSeconds());
  }

  @Test
  void zeroRefillUsesTtlAsRetryAndKeyUsesAHashTag() {
    Policy burst = new Policy("burst", 2, 0L, 1, 30, FailMode.CLOSED);
    TokenBucketMath.Result first = TokenBucketMath.apply(null, burst, 1, NOW);
    TokenBucketMath.Result second = TokenBucketMath.apply(first.state(), burst, 1, NOW);
    TokenBucketMath.Result denied = TokenBucketMath.apply(second.state(), burst, 1, NOW);
    assertFalse(denied.decision().allowed());
    assertEquals(30L, denied.decision().retryAfterSeconds());
    assertEquals("rl:{client-a:burst}", BucketKey.of(PrincipalId.parse("client-a"), burst));
  }
}
