package io.github.systemsdesignchallenger.urlshortener.adapters.in.web;

import io.github.systemsdesignchallenger.urlshortener.domain.UrlShortenerException;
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
  @ExceptionHandler(UrlShortenerException.class)
  ResponseEntity<ProblemDetail> handle(UrlShortenerException ex) {
    HttpStatus status = switch (ex.kind()) {
      case INVALID_REQUEST, INVALID_DESTINATION, INVALID_ALIAS, INVALID_CODE, INVALID_CURSOR, INVALID_IDEMPOTENCY ->
          HttpStatus.BAD_REQUEST;
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case GONE -> HttpStatus.GONE;
      case ALIAS_TAKEN, IDEMPOTENCY_CONFLICT -> HttpStatus.CONFLICT;
      case VERSION_CONFLICT -> HttpStatus.PRECONDITION_FAILED;
      case PRECONDITION_REQUIRED -> HttpStatus.PRECONDITION_REQUIRED;
      case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
      case CODE_EXHAUSTED -> HttpStatus.SERVICE_UNAVAILABLE;
      case PAYLOAD_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
      case DUPLICATE_CODE, DUPLICATE_IDEMPOTENCY -> HttpStatus.CONFLICT;
    };
    ProblemDetail problem = problem(status, ex.getMessage());
    HttpHeaders headers = new HttpHeaders();
    if (ex.retryAfter() != null) {
      headers.set(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1L, ex.retryAfter().toSeconds())));
    }
    return new ResponseEntity<>(problem, headers, status);
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
  ProblemDetail badRequest(Exception ex) {
    return problem(HttpStatus.BAD_REQUEST, "Request is invalid");
  }

  static ProblemDetail problem(HttpStatus status, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(status.getReasonPhrase());
    String correlationId = MDC.get("correlationId");
    if (correlationId != null) {
      problem.setProperty("correlationId", correlationId);
    }
    return problem;
  }
}
