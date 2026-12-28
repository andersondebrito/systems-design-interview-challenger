package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Instant;
import java.util.UUID;

public record JobEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    String correlationId,
    UUID jobId,
    UUID runId,
    String status) {

  public static final int VERSION = 1;
  public static final String CREATED = "job.created";
  public static final String PAUSED = "job.paused";
  public static final String RESUMED = "job.resumed";
  public static final String CLAIMED = "run.claimed";
  public static final String SUCCEEDED = "run.succeeded";
  public static final String FAILED = "run.failed";
  public static final String RETRY_SCHEDULED = "run.retry_scheduled";
  public static final String STALE_REJECTED = "effect.stale_rejected";

  public static JobEvent of(
      String type, Instant now, String correlationId, UUID jobId, UUID runId, String status) {
    return new JobEvent(UUID.randomUUID(), type, VERSION, now, correlationId, jobId, runId, status);
  }
}
