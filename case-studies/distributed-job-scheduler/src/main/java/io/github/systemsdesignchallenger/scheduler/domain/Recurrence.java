package io.github.systemsdesignchallenger.scheduler.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public record Recurrence(
    ScheduleKind kind,
    Instant runAt,
    Integer intervalSeconds,
    Integer maxOccurrences,
    MisfirePolicy misfirePolicy,
    int catchUpLimit) {

  public Recurrence {
    if (kind == null || runAt == null || misfirePolicy == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Schedule is invalid");
    }
    if (catchUpLimit < 1 || catchUpLimit > 5) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Catch-up limit must be between 1 and 5");
    }
    if (kind == ScheduleKind.ONE_TIME) {
      if (intervalSeconds != null || maxOccurrences != null) {
        throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "One-time jobs cannot recur");
      }
    } else {
      if (intervalSeconds == null || intervalSeconds < 60 || intervalSeconds > 86_400) {
        throw new SchedulerException(
            SchedulerException.Kind.INVALID_REQUEST, "Interval must be between 60 and 86400 seconds");
      }
      if (maxOccurrences == null || maxOccurrences < 1 || maxOccurrences > 24) {
        throw new SchedulerException(
            SchedulerException.Kind.INVALID_REQUEST, "Fixed interval jobs need 1 to 24 occurrences");
      }
    }
  }

  public Instant firstDue() {
    return runAt;
  }

  public Instant occurrenceAt(int number) {
    if (kind == ScheduleKind.ONE_TIME) {
      if (number != 1) {
        throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "One-time jobs have one occurrence");
      }
      return runAt;
    }
    if (number < 1 || number > maxOccurrences) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Occurrence is outside the bound");
    }
    return runAt.plus(Duration.ofSeconds((long) intervalSeconds * (number - 1)));
  }

  public MisfirePlan plan(int occurrenceCount, Instant nextDue, Instant now) {
    if (nextDue == null || now.isBefore(nextDue)) {
      return new MisfirePlan(List.of(), nextDue, false);
    }
    if (kind == ScheduleKind.ONE_TIME) {
      return new MisfirePlan(List.of(new Occurrence(1, runAt)), null, true);
    }
    List<Occurrence> missed = new ArrayList<>();
    int number = occurrenceCount + 1;
    Instant cursor = nextDue;
    while (number <= maxOccurrences && !cursor.isAfter(now)) {
      missed.add(new Occurrence(number, cursor));
      number++;
      cursor = cursor.plusSeconds(intervalSeconds);
    }
    if (missed.isEmpty()) {
      return new MisfirePlan(List.of(), nextDue, occurrenceCount >= maxOccurrences);
    }
    List<Occurrence> selected = misfirePolicy == MisfirePolicy.COALESCE
        ? List.of(missed.getLast())
        : List.copyOf(missed.subList(0, Math.min(catchUpLimit, missed.size())));
    int lastNumber = selected.getLast().number();
    if (lastNumber >= maxOccurrences) {
      return new MisfirePlan(selected, null, true);
    }
    return new MisfirePlan(selected, occurrenceAt(lastNumber + 1), false);
  }
}
