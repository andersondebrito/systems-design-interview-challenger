package io.github.systemsdesignchallenger.ratelimiter.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.FailMode;
import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;
import io.github.systemsdesignchallenger.ratelimiter.domain.PrincipalId;
import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdmissionServiceTest {
  @Test
  void failClosedOutageIsUnavailableAndFailOpenIsExplicit() {
    Policy closed = new Policy("demo", 5, 1_000L, 5, 120, FailMode.CLOSED);
    Policy open = new Policy("low-risk", 5, 1_000L, 1, 60, FailMode.OPEN);
    RecordingMetrics metrics = new RecordingMetrics();
    AdmissionService service = new AdmissionService(
        new PolicyCatalog(Map.of("demo", closed, "low-risk", open)),
        (key, policy, cost) -> {
          throw new IllegalStateException("redis down");
        },
        metrics);

    RateLimitException unavailable = assertThrows(
        RateLimitException.class,
        () -> service.admit(PrincipalId.parse("client-a"), "demo", 1));
    assertEquals(RateLimitException.Kind.UNAVAILABLE, unavailable.kind());

    AdmissionDecision fallback = service.admit(PrincipalId.parse("client-a"), "low-risk", 1);
    assertTrue(fallback.allowed());
    assertEquals("fail_open", fallback.outcome());
    assertEquals(List.of("demo:unavailable", "low-risk:fail_open"), metrics.events);
  }

  @Test
  void unknownPolicyAndInvalidCostAreRejectedBeforeTheStore() {
    Policy demo = new Policy("demo", 5, 1_000L, 5, 120, FailMode.CLOSED);
    AdmissionService service = new AdmissionService(
        new PolicyCatalog(Map.of("demo", demo)),
        (key, policy, cost) -> AdmissionDecision.allowed(4, 5, "demo"),
        (policy, decision) -> {});
    assertThrows(
        RateLimitException.class,
        () -> service.admit(PrincipalId.parse("client-a"), "missing", 1));
    assertThrows(
        RateLimitException.class,
        () -> service.admit(PrincipalId.parse("client-a"), "demo", 0));
  }

  private static final class RecordingMetrics implements LimiterMetrics {
    private final List<String> events = new ArrayList<>();

    @Override
    public void record(String policy, String decision) {
      events.add(policy + ":" + decision);
    }
  }
}
