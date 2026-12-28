package io.github.systemsdesignchallenger.messaging.adapters.in.web;

import io.github.systemsdesignchallenger.messaging.application.MessagingService;
import io.github.systemsdesignchallenger.messaging.domain.MessagingException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(MessagingException.class)
  ProblemDetail handle(MessagingException ex) {
    return problem(HttpStatus.valueOf(MessagingService.statusOf(ex)), ex.getMessage());
  }

  @ExceptionHandler({
      MethodArgumentNotValidException.class,
      HttpMessageNotReadableException.class,
      MissingServletRequestParameterException.class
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
