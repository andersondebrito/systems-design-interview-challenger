package io.github.systemsdesignchallenger.feed.adapters.in.web;

import io.github.systemsdesignchallenger.feed.application.FeedService;
import io.github.systemsdesignchallenger.feed.domain.FeedException;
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
  @ExceptionHandler(FeedException.class)
  ProblemDetail handle(FeedException ex) {
    return problem(HttpStatus.valueOf(FeedService.statusOf(ex)), ex.getMessage());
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
