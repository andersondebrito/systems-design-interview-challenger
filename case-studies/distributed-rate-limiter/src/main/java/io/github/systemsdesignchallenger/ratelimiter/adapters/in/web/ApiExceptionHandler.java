package io.github.systemsdesignchallenger.ratelimiter.adapters.in.web;

import io.github.systemsdesignchallenger.ratelimiter.domain.RateLimitException;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(RateLimitException.class)
  ResponseEntity<ProblemDetail> handle(RateLimitException ex) {
    HttpStatus status = switch (ex.kind()) {
      case INVALID_REQUEST, UNKNOWN_POLICY -> HttpStatus.BAD_REQUEST;
      case DENIED -> HttpStatus.TOO_MANY_REQUESTS;
      case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
    };
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
    problem.setTitle(status.getReasonPhrase());
    String correlationId = MDC.get("correlationId");
    if (correlationId != null) {
      problem.setProperty("correlationId", correlationId);
    }
    HttpHeaders headers = new HttpHeaders();
    if (ex.decision() != null) {
      headers.set("RateLimit-Limit", Integer.toString(ex.decision().limit()));
      headers.set("RateLimit-Remaining", Integer.toString(ex.decision().remaining()));
      headers.set("RateLimit-Policy", ex.decision().policy());
      headers.set(HttpHeaders.RETRY_AFTER, Long.toString(ex.decision().retryAfterSeconds()));
      problem.setProperty("remaining", ex.decision().remaining());
      problem.setProperty("retryAfterSeconds", ex.decision().retryAfterSeconds());
      problem.setProperty("limit", ex.decision().limit());
      problem.setProperty("policy", ex.decision().policy());
      problem.setProperty("allowed", false);
    }
    return new ResponseEntity<>(problem, headers, status);
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
  ProblemDetail badRequest(Exception ex) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request is invalid");
    problem.setTitle("Bad Request");
    return problem;
  }
}
