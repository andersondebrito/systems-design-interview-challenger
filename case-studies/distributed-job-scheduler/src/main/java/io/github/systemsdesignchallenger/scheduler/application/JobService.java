package io.github.systemsdesignchallenger.scheduler.application;

import io.github.systemsdesignchallenger.scheduler.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobEvent;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.JobType;
import io.github.systemsdesignchallenger.scheduler.domain.MisfirePolicy;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import io.github.systemsdesignchallenger.scheduler.domain.Payload;
import io.github.systemsdesignchallenger.scheduler.domain.Recurrence;
import io.github.systemsdesignchallenger.scheduler.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.scheduler.domain.ScheduleKind;
import io.github.systemsdesignchallenger.scheduler.domain.SchedulerException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

public final class JobService {
  private static final Logger log = LoggerFactory.getLogger(JobService.class);

  private final JobStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final SchedulerMetrics metrics;

  public JobService(
      JobStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, SchedulerMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public JobView get(OwnerId owner, UUID id) {
    return JobView.from(requireOwned(owner, id));
  }

  public List<RunView> runs(OwnerId owner, UUID id) {
    requireOwned(owner, id);
    return store.runsFor(id).stream().map(RunView::from).toList();
  }

  public BacklogView backlog() {
    BacklogView view = store.backlog(clock.instant());
    metrics.refreshBacklog(view);
    return view;
  }

  public CommandResult create(
      OwnerId owner,
      String jobTypeRaw,
      String scheduleKindRaw,
      Instant runAt,
      Integer intervalSeconds,
      Integer maxOccurrences,
      String misfireRaw,
      Integer catchUpLimit,
      Map<String, String> payloadRaw,
      String idempotencyKey) {
    JobType jobType = JobType.parse(jobTypeRaw);
    ScheduleKind kind = ScheduleKind.parse(scheduleKindRaw);
    MisfirePolicy misfire = MisfirePolicy.parse(misfireRaw);
    int limit = catchUpLimit == null ? 1 : catchUpLimit;
    Recurrence recurrence = new Recurrence(kind, runAt, intervalSeconds, maxOccurrences, misfire, limit);
    Payload payload = new Payload(payloadRaw);
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of(
        "CREATE",
        jobType.name(),
        kind.name(),
        String.valueOf(runAt),
        String.valueOf(intervalSeconds),
        String.valueOf(maxOccurrences),
        misfire.name(),
        String.valueOf(limit),
        payload.canonical());
    return unitOfWork.call(() -> replayOrRun(owner, "CREATE", key, hash, () -> {
      Instant now = clock.instant();
      String correlationId = correlationId();
      Job job = Job.create(UUID.randomUUID(), owner, jobType, recurrence, payload, correlationId, now);
      store.insert(job);
      store.insertEvent(JobEvent.of(JobEvent.CREATED, now, correlationId, job.id(), null, job.status().name()));
      metrics.record("create", "accepted");
      log.info("Created job id={} type={}", job.id(), job.jobType());
      return new CommandResult(201, write(JobView.from(job)), false);
    }));
  }

  public CommandResult pause(OwnerId owner, UUID id, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("PAUSE", id.toString());
    return unitOfWork.call(() -> replayOrRun(owner, "PAUSE", key, hash, () -> {
      Instant now = clock.instant();
      Job job = requireOwned(owner, id).pause(now);
      store.update(job);
      store.insertEvent(JobEvent.of(JobEvent.PAUSED, now, job.correlationId(), job.id(), null, job.status().name()));
      metrics.record("pause", "accepted");
      return new CommandResult(200, write(JobView.from(job)), false);
    }));
  }

  public CommandResult resume(OwnerId owner, UUID id, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("RESUME", id.toString());
    return unitOfWork.call(() -> replayOrRun(owner, "RESUME", key, hash, () -> {
      Instant now = clock.instant();
      Job job = requireOwned(owner, id).resume(now);
      store.update(job);
      store.insertEvent(JobEvent.of(JobEvent.RESUMED, now, job.correlationId(), job.id(), null, job.status().name()));
      metrics.record("resume", "accepted");
      return new CommandResult(200, write(JobView.from(job)), false);
    }));
  }

  public static int statusOf(SchedulerException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case NOT_FOUND -> 404;
      case FORBIDDEN -> 403;
      case CONFLICT, ILLEGAL_TRANSITION, IDEMPOTENCY_CONFLICT -> 409;
      case STALE_LEASE -> 409;
      case TRANSIENT_FAILURE, PERMANENT_FAILURE -> 500;
    };
  }

  private Job requireOwned(OwnerId owner, UUID id) {
    Job job = store.find(id)
        .orElseThrow(() -> new SchedulerException(SchedulerException.Kind.NOT_FOUND, "Job not found"));
    if (!job.ownedBy(owner)) {
      throw new SchedulerException(SchedulerException.Kind.FORBIDDEN, "Job belongs to another owner");
    }
    return job;
  }

  private CommandResult replayOrRun(
      OwnerId owner, String action, IdempotencyKey key, String hash, Supplier<CommandResult> work) {
    return store.findIdempotency(owner, action, key.value())
        .map(stored -> {
          if (!stored.requestHash().equals(hash)) {
            throw new SchedulerException(SchedulerException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency key reused with a different payload");
          }
          return new CommandResult(stored.status(), stored.body(), true);
        })
        .orElseGet(() -> {
          try {
            CommandResult result = work.get();
            store.saveIdempotency(owner, action, key.value(), new StoredResponse(hash, result.status(), result.body()), clock.instant());
            return result;
          } catch (SchedulerException ex) {
            if (ex.kind() == SchedulerException.Kind.INVALID_REQUEST
                || ex.kind() == SchedulerException.Kind.NOT_FOUND
                || ex.kind() == SchedulerException.Kind.FORBIDDEN
                || ex.kind() == SchedulerException.Kind.ILLEGAL_TRANSITION) {
              throw ex;
            }
            throw ex;
          }
        });
  }

  private String write(Object value) {
    return mapper.writeValueAsString(value);
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
  }
}
