package io.github.systemsdesignchallenger.ratelimiter.adapters.in.web;

import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import jakarta.servlet.http.HttpServletResponse;

final class RateLimitHeaders {
  private RateLimitHeaders() {}

  static void write(HttpServletResponse response, AdmissionDecision decision) {
    response.setHeader("RateLimit-Limit", Integer.toString(decision.limit()));
    response.setHeader("RateLimit-Remaining", Integer.toString(decision.remaining()));
    response.setHeader("RateLimit-Policy", decision.policy());
    if (!decision.allowed() || decision.retryAfterSeconds() > 0) {
      response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
    }
    if ("fail_open".equals(decision.outcome())) {
      response.setHeader("X-RateLimit-Fallback", "fail-open");
    }
  }
}
