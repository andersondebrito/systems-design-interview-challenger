package io.github.systemsdesignchallenger.urlshortener.adapters.in.web;

import io.github.systemsdesignchallenger.urlshortener.application.LinkService;
import io.github.systemsdesignchallenger.urlshortener.application.RedirectDecision;
import io.swagger.v3.oas.annotations.Operation;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RedirectController {
  private final LinkService links;

  public RedirectController(LinkService links) {
    this.links = links;
  }

  @GetMapping("/r/{code}")
  @Operation(summary = "Redirect to the current destination")
  ResponseEntity<?> redirect(@PathVariable String code) {
    RedirectDecision decision = links.resolve(code);
    if (decision instanceof RedirectDecision.Found found) {
      return ResponseEntity.status(HttpStatus.FOUND)
          .location(URI.create(found.destination()))
          .cacheControl(CacheControl.noStore().cachePrivate())
          .header("Referrer-Policy", "no-referrer")
          .header("X-Redirect-Source", found.source())
          .build();
    }
    HttpStatus status = decision instanceof RedirectDecision.Gone ? HttpStatus.GONE : HttpStatus.NOT_FOUND;
    ProblemDetail problem = ApiExceptionHandler.problem(
        status, status == HttpStatus.GONE ? "Link is expired or retired" : "Link was not found");
    return ResponseEntity.status(status)
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header(HttpHeaders.CONTENT_TYPE, "application/problem+json")
        .body(problem);
  }
}
