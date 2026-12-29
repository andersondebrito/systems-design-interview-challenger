package io.github.systemsdesignchallenger.analytics.adapters.in.web;

import io.github.systemsdesignchallenger.analytics.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.analytics.application.AnalyticsView;
import io.github.systemsdesignchallenger.analytics.application.IngestService;
import io.github.systemsdesignchallenger.analytics.domain.AnalyticsException;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1")
public class AnalyticsController {
  private final IngestService ingest;
  private final TenantDirectory tenants;

  public AnalyticsController(IngestService ingest, TenantDirectory tenants) {
    this.ingest = ingest;
    this.tenants = tenants;
  }

  @PostMapping("/events")
  ResponseEntity<AnalyticsView.AcceptResponse> accept(Principal principal, @RequestBody JsonNode body) {
    TenantId tenant = tenants.tenantOf(principal.getName());
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(ingest.accept(tenant, parseEvents(body)));
  }

  @GetMapping("/metrics")
  AnalyticsView.MetricsResponse metrics(
      Principal principal,
      @RequestParam Instant from,
      @RequestParam Instant to,
      @RequestParam String bucket,
      @RequestParam(required = false) String type) {
    return ingest.metrics(tenants.tenantOf(principal.getName()), from, to, bucket, type);
  }

  @PostMapping("/ops/retention")
  AnalyticsView.RetentionResponse retention() {
    return ingest.retain();
  }

  @PostMapping("/ops/recompute")
  AnalyticsView.RecomputeResponse recompute(
      @RequestParam String tenant, @RequestParam Instant from, @RequestParam Instant to) {
    return ingest.recompute(TenantId.parse(tenant), from, to);
  }

  @GetMapping("/ops/diagnostics")
  AnalyticsView.DiagnosticsResponse diagnostics() {
    return ingest.diagnostics();
  }

  private static List<IngestService.IncomingEvent> parseEvents(JsonNode body) {
    if (body == null || body.isNull()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Request body is required");
    }
    if (body.has("events")) {
      if (body.has("eventId")) {
        throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Send a single event or a batch");
      }
      JsonNode events = body.get("events");
      if (events == null || !events.isArray()) {
        throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "events must be an array");
      }
      List<IngestService.IncomingEvent> parsed = new ArrayList<>();
      for (JsonNode event : events) {
        parsed.add(parseOne(event));
      }
      return parsed;
    }
    return List.of(parseOne(body));
  }

  private static IngestService.IncomingEvent parseOne(JsonNode node) {
    if (node == null || !node.isObject()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event is invalid");
    }
    if (node.has("payload") || node.has("email") || node.has("userId") || node.has("ip")) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Arbitrary payload and PII fields are rejected");
    }
    try {
      UUID eventId = node.get("eventId") == null ? null : UUID.fromString(node.get("eventId").asText());
      String tenant = node.get("tenant") == null || node.get("tenant").isNull() ? null : node.get("tenant").asText();
      String eventType = node.get("eventType") == null ? null : node.get("eventType").asText();
      Instant occurredAt = node.get("occurredAt") == null ? null : Instant.parse(node.get("occurredAt").asText());
      return new IngestService.IncomingEvent(eventId, tenant, eventType, occurredAt);
    } catch (RuntimeException ex) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event fields are invalid");
    }
  }
}
