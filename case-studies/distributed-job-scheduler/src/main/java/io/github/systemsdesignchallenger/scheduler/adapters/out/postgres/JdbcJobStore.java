package io.github.systemsdesignchallenger.scheduler.adapters.out.postgres;

import io.github.systemsdesignchallenger.scheduler.application.BacklogView;
import io.github.systemsdesignchallenger.scheduler.application.JobStore;
import io.github.systemsdesignchallenger.scheduler.application.StoredResponse;
import io.github.systemsdesignchallenger.scheduler.domain.Job;
import io.github.systemsdesignchallenger.scheduler.domain.JobEvent;
import io.github.systemsdesignchallenger.scheduler.domain.JobRun;
import io.github.systemsdesignchallenger.scheduler.domain.JobStatus;
import io.github.systemsdesignchallenger.scheduler.domain.JobType;
import io.github.systemsdesignchallenger.scheduler.domain.MisfirePolicy;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import io.github.systemsdesignchallenger.scheduler.domain.Payload;
import io.github.systemsdesignchallenger.scheduler.domain.Recurrence;
import io.github.systemsdesignchallenger.scheduler.domain.RunStatus;
import io.github.systemsdesignchallenger.scheduler.domain.ScheduleKind;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

public final class JdbcJobStore implements JobStore {
  private final JdbcClient jdbc;
  private final ObjectMapper mapper;

  public JdbcJobStore(JdbcClient jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  @Override
  public void insert(Job job) {
    jdbc.sql("""
        INSERT INTO jobs (
          id, owner_id, job_type, schedule_kind, run_at, interval_seconds, max_occurrences,
          misfire_policy, catch_up_limit, payload, status, next_due, occurrence_count,
          correlation_id, created_at, updated_at)
        VALUES (
          :id, :owner, :type, :kind, :runAt, :interval, :maxOcc, :misfire, :catchUp, :payload,
          :status, :nextDue, :count, :correlation, :created, :updated)
        """)
        .param("id", job.id())
        .param("owner", job.ownerId().value())
        .param("type", job.jobType().name())
        .param("kind", job.recurrence().kind().name())
        .param("runAt", ts(job.recurrence().runAt()))
        .param("interval", job.recurrence().intervalSeconds())
        .param("maxOcc", job.recurrence().maxOccurrences())
        .param("misfire", job.recurrence().misfirePolicy().name())
        .param("catchUp", job.recurrence().catchUpLimit())
        .param("payload", mapper.writeValueAsString(job.payload().values()))
        .param("status", job.status().name())
        .param("nextDue", ts(job.nextDue()))
        .param("count", job.occurrenceCount())
        .param("correlation", job.correlationId())
        .param("created", ts(job.createdAt()))
        .param("updated", ts(job.updatedAt()))
        .update();
  }

  @Override
  public void update(Job job) {
    jdbc.sql("""
        UPDATE jobs SET status = :status, next_due = :nextDue, occurrence_count = :count, updated_at = :updated
        WHERE id = :id
        """)
        .param("status", job.status().name())
        .param("nextDue", ts(job.nextDue()))
        .param("count", job.occurrenceCount())
        .param("updated", ts(job.updatedAt()))
        .param("id", job.id())
        .update();
  }

  @Override
  public Optional<Job> find(UUID id) {
    return jdbc.sql("SELECT * FROM jobs WHERE id = :id")
        .param("id", id)
        .query(this::mapJob)
        .optional();
  }

  @Override
  public List<Job> lockDueJobs(Instant now, int limit) {
    return jdbc.sql("""
        SELECT * FROM jobs
        WHERE status = 'ACTIVE' AND next_due IS NOT NULL AND next_due <= :now
        ORDER BY next_due, id
        FOR UPDATE SKIP LOCKED
        LIMIT :limit
        """)
        .param("now", ts(now))
        .param("limit", limit)
        .query(this::mapJob)
        .list();
  }

  @Override
  public void insertRun(JobRun run) {
    jdbc.sql("""
        INSERT INTO job_runs (
          id, job_id, occurrence_number, scheduled_for, status, attempt, fencing_generation,
          lease_owner, lease_expires_at, next_attempt_at, last_error, created_at, updated_at)
        VALUES (
          :id, :jobId, :number, :scheduled, :status, :attempt, :generation,
          :owner, :lease, :nextAttempt, :error, :created, :updated)
        ON CONFLICT (job_id, scheduled_for) DO NOTHING
        """)
        .param("id", run.id())
        .param("jobId", run.jobId())
        .param("number", run.occurrenceNumber())
        .param("scheduled", ts(run.scheduledFor()))
        .param("status", run.status().name())
        .param("attempt", run.attempt())
        .param("generation", run.fencingGeneration())
        .param("owner", run.leaseOwner())
        .param("lease", ts(run.leaseExpiresAt()))
        .param("nextAttempt", ts(run.nextAttemptAt()))
        .param("error", run.lastError())
        .param("created", ts(run.createdAt()))
        .param("updated", ts(run.updatedAt()))
        .update();
  }

  @Override
  public void updateRun(JobRun run) {
    jdbc.sql("""
        UPDATE job_runs SET
          status = :status, attempt = :attempt, fencing_generation = :generation,
          lease_owner = :owner, lease_expires_at = :lease, next_attempt_at = :nextAttempt,
          last_error = :error, updated_at = :updated
        WHERE id = :id
        """)
        .param("status", run.status().name())
        .param("attempt", run.attempt())
        .param("generation", run.fencingGeneration())
        .param("owner", run.leaseOwner())
        .param("lease", ts(run.leaseExpiresAt()))
        .param("nextAttempt", ts(run.nextAttemptAt()))
        .param("error", run.lastError())
        .param("updated", ts(run.updatedAt()))
        .param("id", run.id())
        .update();
  }

  @Override
  public Optional<JobRun> findRun(UUID id) {
    return jdbc.sql("SELECT * FROM job_runs WHERE id = :id").param("id", id).query(this::mapRun).optional();
  }

  @Override
  public Optional<JobRun> lockRun(UUID id) {
    return jdbc.sql("SELECT * FROM job_runs WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(this::mapRun)
        .optional();
  }

  @Override
  public List<JobRun> runsFor(UUID jobId) {
    return jdbc.sql("SELECT * FROM job_runs WHERE job_id = :jobId ORDER BY occurrence_number")
        .param("jobId", jobId)
        .query(this::mapRun)
        .list();
  }

  @Override
  public List<UUID> lockClaimable(Instant now, int limit) {
    return jdbc.sql("""
        SELECT r.id FROM job_runs r
        JOIN jobs j ON j.id = r.job_id
        WHERE (
            (j.status <> 'PAUSED' AND r.status IN ('PENDING', 'RETRY_SCHEDULED')
              AND (r.next_attempt_at IS NULL OR r.next_attempt_at <= :now))
            OR (r.status = 'RUNNING' AND r.lease_expires_at <= :now)
          )
        ORDER BY r.scheduled_for, r.id
        FOR UPDATE OF r SKIP LOCKED
        LIMIT :limit
        """)
        .param("now", ts(now))
        .param("limit", limit)
        .query(UUID.class)
        .list();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key) {
    return jdbc.sql("""
        SELECT request_hash, response_status, response_body
        FROM idempotency_records
        WHERE owner_id = :owner AND action = :action AND idempotency_key = :key
        """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(rs.getString("request_hash"), rs.getInt("response_status"), rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
        INSERT INTO idempotency_records (owner_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
        VALUES (:owner, :action, :key, :hash, :status, :body, :created)
        """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("created", ts(now))
        .update();
  }

  @Override
  public void insertEvent(JobEvent event) {
    jdbc.sql("""
        INSERT INTO job_events (event_id, event_type, event_version, occurred_at, correlation_id, job_id, run_id, status)
        VALUES (:id, :type, :version, :occurred, :correlation, :jobId, :runId, :status)
        """)
        .param("id", event.eventId())
        .param("type", event.eventType())
        .param("version", event.eventVersion())
        .param("occurred", ts(event.occurredAt()))
        .param("correlation", event.correlationId())
        .param("jobId", event.jobId())
        .param("runId", event.runId())
        .param("status", event.status())
        .update();
  }

  @Override
  public BacklogView backlog(Instant now) {
    Map<String, Long> jobs = counts("SELECT status, COUNT(*) AS n FROM jobs GROUP BY status");
    Map<String, Long> runs = counts("SELECT status, COUNT(*) AS n FROM job_runs GROUP BY status");
    long dueJobs = jdbc.sql("SELECT COUNT(*) FROM jobs WHERE status = 'ACTIVE' AND next_due IS NOT NULL AND next_due <= :now")
        .param("now", ts(now))
        .query(Long.class)
        .single();
    long claimable = jdbc.sql("""
        SELECT COUNT(*) FROM job_runs r
        JOIN jobs j ON j.id = r.job_id
        WHERE (j.status <> 'PAUSED' AND r.status IN ('PENDING', 'RETRY_SCHEDULED')
            AND (r.next_attempt_at IS NULL OR r.next_attempt_at <= :now))
           OR (r.status = 'RUNNING' AND r.lease_expires_at <= :now)
        """)
        .param("now", ts(now))
        .query(Long.class)
        .single();
    return new BacklogView(jobs, runs, dueJobs, claimable);
  }

  @Override
  public int effectCount(UUID runId) {
    return jdbc.sql("SELECT COUNT(*) FROM job_effects WHERE run_id = :id")
        .param("id", runId)
        .query(Integer.class)
        .single();
  }

  @Override
  public int runCount(UUID jobId) {
    return jdbc.sql("SELECT COUNT(*) FROM job_runs WHERE job_id = :id")
        .param("id", jobId)
        .query(Integer.class)
        .single();
  }

  private Map<String, Long> counts(String sql) {
    Map<String, Long> values = new LinkedHashMap<>();
    jdbc.sql(sql).query((rs, row) -> {
      values.put(rs.getString("status"), rs.getLong("n"));
      return null;
    }).list();
    return values;
  }

  private Job mapJob(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Map<String, String> payload = mapper.readValue(rs.getString("payload"), new TypeReference<>() {});
    Recurrence recurrence = new Recurrence(
        ScheduleKind.valueOf(rs.getString("schedule_kind")),
        instant(rs.getTimestamp("run_at")),
        (Integer) rs.getObject("interval_seconds"),
        (Integer) rs.getObject("max_occurrences"),
        MisfirePolicy.valueOf(rs.getString("misfire_policy")),
        rs.getInt("catch_up_limit"));
    return new Job(
        rs.getObject("id", UUID.class),
        OwnerId.parse(rs.getString("owner_id")),
        JobType.valueOf(rs.getString("job_type")),
        recurrence,
        new Payload(payload),
        JobStatus.valueOf(rs.getString("status")),
        instant(rs.getTimestamp("next_due")),
        rs.getInt("occurrence_count"),
        rs.getString("correlation_id"),
        instant(rs.getTimestamp("created_at")),
        instant(rs.getTimestamp("updated_at")));
  }

  private JobRun mapRun(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new JobRun(
        rs.getObject("id", UUID.class),
        rs.getObject("job_id", UUID.class),
        rs.getInt("occurrence_number"),
        instant(rs.getTimestamp("scheduled_for")),
        RunStatus.valueOf(rs.getString("status")),
        rs.getInt("attempt"),
        rs.getLong("fencing_generation"),
        rs.getString("lease_owner"),
        instant(rs.getTimestamp("lease_expires_at")),
        instant(rs.getTimestamp("next_attempt_at")),
        rs.getString("last_error"),
        instant(rs.getTimestamp("created_at")),
        instant(rs.getTimestamp("updated_at")));
  }

  private static Timestamp ts(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }

  private static Instant instant(Timestamp timestamp) {
    return timestamp == null ? null : timestamp.toInstant();
  }
}
