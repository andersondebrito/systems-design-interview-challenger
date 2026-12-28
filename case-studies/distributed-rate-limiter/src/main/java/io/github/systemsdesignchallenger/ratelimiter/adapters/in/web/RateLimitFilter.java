package io.github.systemsdesignchallenger.ratelimiter.adapters.in.web;

import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionService;
import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.PrincipalId;
import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class RateLimitFilter extends OncePerRequestFilter {
  static final String DECISION_ATTRIBUTE = "rateLimitDecision";

  private final AdmissionService admissions;

  public RateLimitFilter(AdmissionService admissions) {
    this.admissions = admissions;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return !"/api/v1/sample".equals(path) && !"/api/v1/low-risk".equals(path);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Principal principal = request.getUserPrincipal();
    if (principal == null) {
      filterChain.doFilter(request, response);
      return;
    }
    String policy = "/api/v1/low-risk".equals(request.getRequestURI()) ? "low-risk" : "sample";
    try {
      AdmissionDecision decision = admissions.admit(PrincipalId.parse(principal.getName()), policy, 1);
      request.setAttribute(DECISION_ATTRIBUTE, decision);
      RateLimitHeaders.write(response, decision);
      filterChain.doFilter(request, response);
    } catch (RateLimitException ex) {
      if (ex.kind() == RateLimitException.Kind.DENIED && ex.decision() != null) {
        RateLimitHeaders.write(response, ex.decision());
        writeProblem(response, 429, "Rate limit exceeded");
        return;
      }
      if (ex.kind() == RateLimitException.Kind.UNAVAILABLE) {
        writeProblem(response, 503, "Rate limiter dependency unavailable");
        return;
      }
      throw ex;
    }
  }

  private static void writeProblem(HttpServletResponse response, int status, String detail) throws IOException {
    response.setStatus(status);
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.getWriter().write(
        "{\"title\":\"" + (status == 429 ? "Too Many Requests" : "Service Unavailable")
            + "\",\"status\":" + status + ",\"detail\":\"" + detail + "\"}");
  }
}
