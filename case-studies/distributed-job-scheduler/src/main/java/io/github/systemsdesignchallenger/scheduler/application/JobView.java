package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.Job;
import java.time.Instant;
import java.util.UUID;

public record JobView(
    UUID id,
    String jobType,
    String scheduleKind,
    Instant runAt,
    Integer intervalSeconds,
    Integer maxOccurrences,
    String misfirePolicy,
    int catchUpLimit,
    String status,
    Instant nextDue,
    int occurrenceCount,
    String correlationId) {

  public static JobView from(Job job) {
    return new JobView(
        job.id(),
        job.jobType().name(),
        job.recurrence().kind().name(),
        job.recurrence().runAt(),
        job.recurrence().intervalSeconds(),
        job.recurrence().maxOccurrences(),
        job.recurrence().misfirePolicy().name(),
        job.recurrence().catchUpLimit(),
        job.status().name(),
        job.nextDue(),
        job.occurrenceCount(),
        job.correlationId());
  }
}
