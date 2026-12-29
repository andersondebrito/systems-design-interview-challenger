package io.github.systemsdesignchallenger.ledger.adapters.in.web;

import io.github.systemsdesignchallenger.ledger.domain.LedgerException;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(LedgerException.class)
  ProblemDetail handle(LedgerException ex) {
    HttpStatus status = switch (ex.kind()) {
      case INVALID_REQUEST, UNBALANCED, CURRENCY_MISMATCH, OVERFLOW -> HttpStatus.BAD_REQUEST;
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case FORBIDDEN -> HttpStatus.FORBIDDEN;
      case CONFLICT, INSUFFICIENT_FUNDS, IDEMPOTENCY_CONFLICT -> HttpStatus.CONFLICT;
    };
    return problem(status, ex.getMessage());
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ProblemDetail integrity(DataIntegrityViolationException ex) {
    return problem(HttpStatus.CONFLICT, "Ledger constraint rejected the write");
  }

  @ExceptionHandler({
      MethodArgumentNotValidException.class,
      HttpMessageNotReadableException.class,
      MissingRequestHeaderException.class
    })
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
