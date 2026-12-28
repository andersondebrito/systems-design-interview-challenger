package io.github.systemsdesignchallenger.search.adapters.in.web;

import io.github.systemsdesignchallenger.search.application.CatalogService;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(SearchException.class)
  ProblemDetail handle(SearchException ex) {
    return problem(HttpStatus.valueOf(CatalogService.statusOf(ex)), ex.getMessage());
  }

  @ExceptionHandler({
      MethodArgumentNotValidException.class,
      HttpMessageNotReadableException.class,
      MissingServletRequestParameterException.class,
      MissingRequestHeaderException.class
  })
  ProblemDetail badRequest(Exception ex) {
    return problem(HttpStatus.BAD_REQUEST, "Request is invalid");
  }

  @ExceptionHandler(IllegalStateException.class)
  ProblemDetail failed(IllegalStateException ex) {
    return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Request failed");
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
