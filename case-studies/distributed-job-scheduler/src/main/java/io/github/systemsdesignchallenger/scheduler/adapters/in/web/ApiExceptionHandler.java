package io.github.systemsdesignchallenger.scheduler.adapters.in.web;

import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(SchedulerException.class)
  ProblemDetail handle(SchedulerException ex) {
    HttpStatus status = HttpStatus.valueOf(JobService.statusOf(ex));
    return problem(status, ex.getMessage());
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
