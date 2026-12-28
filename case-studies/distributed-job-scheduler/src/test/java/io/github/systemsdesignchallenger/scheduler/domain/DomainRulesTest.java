package io.github.systemsdesignchallenger.scheduler.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  private static final Instant T0 = Instant.parse("2026-12-28T12:00:00Z");

  @Test
  void rejectsUntrustedTypeAndUnboundedRecurrence() {
    assertThrows(SchedulerException.class, () -> JobType.parse("SHELL"));
    assertThrows(
        SchedulerException.class,
        () -> new Recurrence(ScheduleKind.FIXED_INTERVAL, T0, 30, 4, MisfirePolicy.COALESCE, 1));
    assertThrows(
        SchedulerException.class,
        () -> new Recurrence(ScheduleKind.FIXED_INTERVAL, T0, 60, 100, MisfirePolicy.COALESCE, 1));
    assertThrows(SchedulerException.class, () -> new Payload(Map.of("reportName", "daily", "command", "rm")));
  }

  @Test
  void dueSchedulingAndMisfirePolicies() {
    Recurrence coalesce = new Recurrence(ScheduleKind.FIXED_INTERVAL, T0, 60, 5, MisfirePolicy.COALESCE, 1);
    MisfirePlan onTime = coalesce.plan(0, T0, T0);
    assertEquals(1, onTime.due().size());
    assertEquals(1, onTime.due().getFirst().number());
    MisfirePlan late = coalesce.plan(0, T0, T0.plusSeconds(150));
    assertEquals(1, late.due().size());
    assertEquals(3, late.due().getFirst().number());
    assertEquals(T0.plusSeconds(180), late.nextDue());

    Recurrence catchUp = new Recurrence(ScheduleKind.FIXED_INTERVAL, T0, 60, 5, MisfirePolicy.CATCH_UP, 2);
    MisfirePlan limited = catchUp.plan(0, T0, T0.plusSeconds(150));
    assertEquals(2, limited.due().size());
    assertEquals(1, limited.due().getFirst().number());
    assertEquals(2, limited.due().getLast().number());
    assertEquals(T0.plusSeconds(120), limited.nextDue());
  }

  @Test
  void pauseResumeAndOldLease() {
    Recurrence recurrence = new Recurrence(ScheduleKind.ONE_TIME, T0, null, null, MisfirePolicy.COALESCE, 1);
    Job job = Job.create(
        UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
        OwnerId.parse("client-a"),
        JobType.SYNTHETIC_REPORT,
        recurrence,
        new Payload(Map.of("reportName", "daily")),
        "corr-1",
        T0);
    Job paused = job.pause(T0.plusSeconds(1));
    assertEquals(JobStatus.PAUSED, paused.status());
    assertEquals(JobStatus.ACTIVE, paused.resume(T0.plusSeconds(2)).status());

    JobRun run = JobRun.pending(UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"), job.id(), new Occurrence(1, T0), T0);
    JobRun claimed = run.claim(WorkerId.parse("worker-1"), T0, Duration.ofSeconds(10));
    assertEquals(1, claimed.fencingGeneration());
    claimed.requireLease(WorkerId.parse("worker-1"), 1, T0.plusSeconds(5));
    assertThrows(
        SchedulerException.class, () -> claimed.requireLease(WorkerId.parse("worker-1"), 1, T0.plusSeconds(10)));
    JobRun recovered = claimed.claim(WorkerId.parse("worker-2"), T0.plusSeconds(10), Duration.ofSeconds(10));
    assertEquals(2, recovered.fencingGeneration());
    assertEquals(1, recovered.attempt());
    assertThrows(
        SchedulerException.class, () -> recovered.requireLease(WorkerId.parse("worker-1"), 1, T0.plusSeconds(11)));
  }

  @Test
  void retryBackoffUsesInjectedClockAndJitter() {
    RetryPolicy policy = new RetryPolicy(3, Duration.ofSeconds(2), 1000);
    UUID runId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    Instant next = policy.nextRetryAt(T0, 1, runId);
    assertTrue(!next.isBefore(T0.plusSeconds(2)));
    assertTrue(next.isBefore(T0.plusSeconds(3)));
    assertEquals(next, policy.nextRetryAt(T0, 1, runId));
    assertTrue(policy.exhausted(3));
  }
}
