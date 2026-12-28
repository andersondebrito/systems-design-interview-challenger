package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Instant;
import java.util.UUID;

public record Job(
    UUID id,
    OwnerId ownerId,
    JobType jobType,
    Recurrence recurrence,
    Payload payload,
    JobStatus status,
    Instant nextDue,
    int occurrenceCount,
    String correlationId,
    Instant createdAt,
    Instant updatedAt) {

  public static Job create(
      UUID id,
      OwnerId ownerId,
      JobType jobType,
      Recurrence recurrence,
      Payload payload,
      String correlationId,
      Instant now) {
    return new Job(
        id, ownerId, jobType, recurrence, payload, JobStatus.ACTIVE, recurrence.firstDue(), 0, correlationId, now, now);
  }

  public boolean ownedBy(OwnerId owner) {
    return ownerId.equals(owner);
  }

  public Job pause(Instant now) {
    if (status != JobStatus.ACTIVE) {
      throw new SchedulerException(SchedulerException.Kind.ILLEGAL_TRANSITION, "Only an active job can be paused");
    }
    return copy(JobStatus.PAUSED, nextDue, occurrenceCount, now);
  }

  public Job resume(Instant now) {
    if (status != JobStatus.PAUSED) {
      throw new SchedulerException(SchedulerException.Kind.ILLEGAL_TRANSITION, "Only a paused job can be resumed");
    }
    return copy(JobStatus.ACTIVE, nextDue, occurrenceCount, now);
  }

  public Job afterMaterialize(MisfirePlan plan, Instant now) {
    if (status != JobStatus.ACTIVE) {
      throw new SchedulerException(SchedulerException.Kind.ILLEGAL_TRANSITION, "Only an active job can schedule");
    }
    int nextCount = plan.due().isEmpty() ? occurrenceCount : plan.due().getLast().number();
    JobStatus nextStatus = plan.completed() ? JobStatus.COMPLETED : JobStatus.ACTIVE;
    return copy(nextStatus, plan.nextDue(), nextCount, now);
  }

  private Job copy(JobStatus nextStatus, Instant due, int count, Instant now) {
    return new Job(id, ownerId, jobType, recurrence, payload, nextStatus, due, count, correlationId, createdAt, now);
  }
}
