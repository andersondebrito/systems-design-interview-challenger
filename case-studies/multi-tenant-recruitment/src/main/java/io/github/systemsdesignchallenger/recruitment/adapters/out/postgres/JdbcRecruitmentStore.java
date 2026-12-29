package io.github.systemsdesignchallenger.recruitment.adapters.out.postgres;

import io.github.systemsdesignchallenger.recruitment.application.RecruitmentView;
import io.github.systemsdesignchallenger.recruitment.application.port.RecruitmentStore;
import io.github.systemsdesignchallenger.recruitment.domain.ActorId;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationCursor;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationStatus;
import io.github.systemsdesignchallenger.recruitment.domain.CandidateCode;
import io.github.systemsdesignchallenger.recruitment.domain.JobTitle;
import io.github.systemsdesignchallenger.recruitment.domain.Role;
import io.github.systemsdesignchallenger.recruitment.domain.TenantId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcRecruitmentStore implements RecruitmentStore {
  private final JdbcClient jdbc;

  public JdbcRecruitmentStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Membership> findMembership(ActorId actorId) {
    return jdbc.sql("""
            SELECT tenant_id, role FROM memberships WHERE actor_id = :actor
            """)
        .param("actor", actorId.value())
        .query((rs, row) -> new Membership(TenantId.parse(rs.getString("tenant_id")), Role.parse(rs.getString("role"))))
        .optional();
  }

  @Override
  public void lockTenant(TenantId tenantId) {
    jdbc.sql("SELECT id FROM tenants WHERE id = :id FOR UPDATE")
        .param("id", tenantId.value())
        .query(String.class)
        .single();
  }

  @Override
  public int maxApplications(TenantId tenantId) {
    return jdbc.sql("SELECT max_applications FROM tenants WHERE id = :id")
        .param("id", tenantId.value())
        .query(Integer.class)
        .single();
  }

  @Override
  public int countApplications(TenantId tenantId, ApplicationStatus status) {
    if (status == null) {
      return jdbc.sql("SELECT count(*) FROM applications WHERE tenant_id = :tenant")
          .param("tenant", tenantId.value())
          .query(Integer.class)
          .single();
    }
    return jdbc.sql("""
            SELECT count(*) FROM applications WHERE tenant_id = :tenant AND status = :status
            """)
        .param("tenant", tenantId.value())
        .param("status", status.name())
        .query(Integer.class)
        .single();
  }

  @Override
  public void insertJob(TenantId tenantId, UUID id, JobTitle title, ActorId createdBy, Instant now) {
    jdbc.sql("""
            INSERT INTO jobs (tenant_id, id, title, created_by, created_at)
            VALUES (:tenant, :id, :title, :actor, :now)
            """)
        .param("tenant", tenantId.value())
        .param("id", id)
        .param("title", title.value())
        .param("actor", createdBy.value())
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public boolean jobExists(TenantId tenantId, UUID jobId) {
    return jdbc.sql("SELECT 1 FROM jobs WHERE tenant_id = :tenant AND id = :id")
        .param("tenant", tenantId.value())
        .param("id", jobId)
        .query(Integer.class)
        .optional()
        .isPresent();
  }

  @Override
  public boolean candidateExists(TenantId tenantId, CandidateCode candidate) {
    return jdbc.sql("SELECT 1 FROM candidates WHERE tenant_id = :tenant AND id = :id")
        .param("tenant", tenantId.value())
        .param("id", candidate.value())
        .query(Integer.class)
        .optional()
        .isPresent();
  }

  @Override
  public void insertApplication(ApplicationRow row) {
    jdbc.sql("""
            INSERT INTO applications
              (tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at)
            VALUES
              (:tenant, :id, :job, :candidate, :status, :version, :created, :updated)
            """)
        .param("tenant", row.tenantId().value())
        .param("id", row.id())
        .param("job", row.jobId())
        .param("candidate", row.candidateCode().value())
        .param("status", row.status().name())
        .param("version", row.version())
        .param("created", Timestamp.from(row.createdAt()))
        .param("updated", Timestamp.from(row.updatedAt()))
        .update();
  }

  @Override
  public Optional<ApplicationRow> findApplication(TenantId tenantId, UUID id) {
    return load(tenantId, id, false);
  }

  @Override
  public Optional<ApplicationRow> lockApplication(TenantId tenantId, UUID id) {
    return load(tenantId, id, true);
  }

  @Override
  public boolean updateStatus(
      TenantId tenantId, UUID id, ApplicationStatus from, ApplicationStatus to, long expectedVersion, Instant now) {
    int updated = jdbc.sql("""
            UPDATE applications
            SET status = :to, version = version + 1, updated_at = :now
            WHERE tenant_id = :tenant AND id = :id AND status = :from AND version = :version
            """)
        .param("to", to.name())
        .param("now", Timestamp.from(now))
        .param("tenant", tenantId.value())
        .param("id", id)
        .param("from", from.name())
        .param("version", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public List<ApplicationRow> listApplications(
      TenantId tenantId, ApplicationStatus status, ApplicationCursor cursor, int limit) {
    if (cursor == null && status == null) {
      return jdbc.sql("""
              SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
              FROM applications
              WHERE tenant_id = :tenant
              ORDER BY created_at DESC, id DESC
              LIMIT :limit
              """)
          .param("tenant", tenantId.value())
          .param("limit", limit)
          .query(this::mapApplication)
          .list();
    }
    if (cursor == null) {
      return jdbc.sql("""
              SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
              FROM applications
              WHERE tenant_id = :tenant AND status = :status
              ORDER BY created_at DESC, id DESC
              LIMIT :limit
              """)
          .param("tenant", tenantId.value())
          .param("status", status.name())
          .param("limit", limit)
          .query(this::mapApplication)
          .list();
    }
    if (status == null) {
      return jdbc.sql("""
              SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
              FROM applications
              WHERE tenant_id = :tenant
                AND (created_at, id) < (:created, :id)
              ORDER BY created_at DESC, id DESC
              LIMIT :limit
              """)
          .param("tenant", tenantId.value())
          .param("created", Timestamp.from(cursor.createdAt()))
          .param("id", cursor.applicationId())
          .param("limit", limit)
          .query(this::mapApplication)
          .list();
    }
    return jdbc.sql("""
            SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
            FROM applications
            WHERE tenant_id = :tenant AND status = :status
              AND (created_at, id) < (:created, :id)
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
        .param("tenant", tenantId.value())
        .param("status", status.name())
        .param("created", Timestamp.from(cursor.createdAt()))
        .param("id", cursor.applicationId())
        .param("limit", limit)
        .query(this::mapApplication)
        .list();
  }

  @Override
  public void insertHistory(
      TenantId tenantId,
      UUID id,
      UUID applicationId,
      ApplicationStatus from,
      ApplicationStatus to,
      ActorId actorId,
      long version,
      Instant now) {
    jdbc.sql("""
            INSERT INTO application_history
              (tenant_id, id, application_id, from_status, to_status, actor_id, version, created_at)
            VALUES
              (:tenant, :id, :application, :from, :to, :actor, :version, :now)
            """)
        .param("tenant", tenantId.value())
        .param("id", id)
        .param("application", applicationId)
        .param("from", from == null ? null : from.name())
        .param("to", to.name())
        .param("actor", actorId.value())
        .param("version", version)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public List<RecruitmentView.HistoryEntry> listHistory(TenantId tenantId, UUID applicationId) {
    return jdbc.sql("""
            SELECT id, from_status, to_status, actor_id, version, created_at
            FROM application_history
            WHERE tenant_id = :tenant AND application_id = :application
            ORDER BY created_at, id
            """)
        .param("tenant", tenantId.value())
        .param("application", applicationId)
        .query((rs, row) -> new RecruitmentView.HistoryEntry(
            rs.getObject("id", UUID.class),
            rs.getString("from_status"),
            rs.getString("to_status"),
            rs.getString("actor_id"),
            rs.getLong("version"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(TenantId tenantId, ActorId actorId, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE tenant_id = :tenant AND actor_id = :actor AND action = :action AND idempotency_key = :key
            """)
        .param("tenant", tenantId.value())
        .param("actor", actorId.value())
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(
            rs.getString("request_hash"), rs.getInt("response_status"), rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(
      TenantId tenantId, ActorId actorId, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (tenant_id, actor_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:tenant, :actor, :action, :key, :hash, :status, :body, :now)
            """)
        .param("tenant", tenantId.value())
        .param("actor", actorId.value())
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertAudit(UUID id, TenantId tenantId, ActorId actorId, String action, String resourceId, Instant now) {
    jdbc.sql("""
            INSERT INTO audit_log (id, tenant_id, actor_id, action, resource_id, created_at)
            VALUES (:id, :tenant, :actor, :action, :resource, :now)
            """)
        .param("id", id)
        .param("tenant", tenantId.value())
        .param("actor", actorId.value())
        .param("action", action)
        .param("resource", resourceId)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public List<RecruitmentView.AuditEntry> listAudit(TenantId tenantId, int limit) {
    return jdbc.sql("""
            SELECT id, actor_id, action, resource_id, created_at
            FROM audit_log
            WHERE tenant_id = :tenant
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
        .param("tenant", tenantId.value())
        .param("limit", limit)
        .query((rs, row) -> new RecruitmentView.AuditEntry(
            rs.getObject("id", UUID.class),
            rs.getString("actor_id"),
            rs.getString("action"),
            rs.getString("resource_id"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public void insertOutbox(
      UUID eventId,
      TenantId tenantId,
      String eventType,
      int eventVersion,
      String partitionKey,
      String payload,
      Instant now) {
    jdbc.sql("""
            INSERT INTO outbox
              (event_id, tenant_id, event_type, event_version, partition_key, payload, created_at)
            VALUES
              (:id, :tenant, :type, :version, :key, :payload, :now)
            """)
        .param("id", eventId)
        .param("tenant", tenantId.value())
        .param("type", eventType)
        .param("version", eventVersion)
        .param("key", partitionKey)
        .param("payload", payload)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int batchSize) {
    return jdbc.sql("""
            SELECT event_id, partition_key, payload
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """)
        .param("batch", batchSize)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class), rs.getString("partition_key"), rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("""
            UPDATE outbox SET published_at = :now, last_error = NULL
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("""
            UPDATE outbox SET attempts = attempts + 1, last_error = :error
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, Instant now) {
    int inserted = jdbc.sql("""
            INSERT INTO consumer_inbox (event_id, processed_at)
            VALUES (:id, :now)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("now", Timestamp.from(now))
        .update();
    return inserted == 1;
  }

  @Override
  public void insertNotification(UUID eventId, TenantId tenantId, UUID applicationId, String status, Instant now) {
    jdbc.sql("""
            INSERT INTO notifications (event_id, tenant_id, application_id, status, created_at)
            VALUES (:id, :tenant, :application, :status, :now)
            """)
        .param("id", eventId)
        .param("tenant", tenantId.value())
        .param("application", applicationId)
        .param("status", status)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public int unpublishedCount() {
    return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Integer.class).single();
  }

  @Override
  public int jobCount() {
    return jdbc.sql("SELECT count(*) FROM jobs").query(Integer.class).single();
  }

  @Override
  public int applicationCount() {
    return jdbc.sql("SELECT count(*) FROM applications").query(Integer.class).single();
  }

  @Override
  public int notificationCount() {
    return jdbc.sql("SELECT count(*) FROM notifications").query(Integer.class).single();
  }

  @Override
  public List<ApplicationRow> findRejectedBefore(TenantId tenantId, Instant cutoff, int limit) {
    return jdbc.sql("""
            SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
            FROM applications
            WHERE tenant_id = :tenant AND status = 'REJECTED' AND updated_at < :cutoff
            ORDER BY updated_at, id
            LIMIT :limit
            """)
        .param("tenant", tenantId.value())
        .param("cutoff", Timestamp.from(cutoff))
        .param("limit", limit)
        .query(this::mapApplication)
        .list();
  }

  @Override
  public void deleteHistory(TenantId tenantId, UUID applicationId) {
    jdbc.sql("""
            DELETE FROM application_history
            WHERE tenant_id = :tenant AND application_id = :application
            """)
        .param("tenant", tenantId.value())
        .param("application", applicationId)
        .update();
  }

  @Override
  public void deleteApplication(TenantId tenantId, UUID applicationId) {
    jdbc.sql("DELETE FROM applications WHERE tenant_id = :tenant AND id = :id")
        .param("tenant", tenantId.value())
        .param("id", applicationId)
        .update();
  }

  private Optional<ApplicationRow> load(TenantId tenantId, UUID id, boolean lock) {
    String sql = """
        SELECT tenant_id, id, job_id, candidate_id, status, version, created_at, updated_at
        FROM applications
        WHERE tenant_id = :tenant AND id = :id
        """ + (lock ? " FOR UPDATE" : "");
    return jdbc.sql(sql)
        .param("tenant", tenantId.value())
        .param("id", id)
        .query(this::mapApplication)
        .optional();
  }

  private ApplicationRow mapApplication(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new ApplicationRow(
        TenantId.parse(rs.getString("tenant_id")),
        rs.getObject("id", UUID.class),
        rs.getObject("job_id", UUID.class),
        CandidateCode.parse(rs.getString("candidate_id")),
        ApplicationStatus.parse(rs.getString("status")),
        rs.getLong("version"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
