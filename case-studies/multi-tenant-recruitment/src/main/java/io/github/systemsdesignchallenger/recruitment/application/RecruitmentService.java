package io.github.systemsdesignchallenger.recruitment.application;

import io.github.systemsdesignchallenger.recruitment.application.port.RecruitmentStore;
import io.github.systemsdesignchallenger.recruitment.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.recruitment.domain.AccessRules;
import io.github.systemsdesignchallenger.recruitment.domain.ActorId;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationCursor;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationStatus;
import io.github.systemsdesignchallenger.recruitment.domain.CandidateCode;
import io.github.systemsdesignchallenger.recruitment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.recruitment.domain.IfMatchVersion;
import io.github.systemsdesignchallenger.recruitment.domain.JobTitle;
import io.github.systemsdesignchallenger.recruitment.domain.RecruitmentEvent;
import io.github.systemsdesignchallenger.recruitment.domain.RecruitmentException;
import io.github.systemsdesignchallenger.recruitment.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.recruitment.domain.Role;
import io.github.systemsdesignchallenger.recruitment.domain.TenantId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.ObjectMapper;

public final class RecruitmentService {
  private final RecruitmentStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final RecruitmentMetrics metrics;
  private final Duration rejectedAfter;

  public RecruitmentService(
      RecruitmentStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      RecruitmentMetrics metrics,
      Duration rejectedAfter) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.rejectedAfter = rejectedAfter;
  }

  public IdempotentResponse createJob(ActorId actor, IdempotencyKey key, String title) {
    JobTitle jobTitle = JobTitle.parse(title);
    String fingerprint = RequestFingerprint.of("CREATE_JOB\n" + jobTitle.value());
    return unitOfWork.call(() -> {
      Membership membership = membership(actor);
      AccessRules.requireCreateJob(membership.role());
      IdempotentResponse replay = replay(membership.tenantId(), actor, "CREATE_JOB", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("create_job", "replay");
        return replay;
      }
      Instant now = clock.instant();
      UUID id = UUID.randomUUID();
      store.insertJob(membership.tenantId(), id, jobTitle, actor, now);
      RecruitmentView.JobView view = new RecruitmentView.JobView(id, jobTitle.value(), actor.value(), now);
      String body = write(view);
      store.insertAudit(UUID.randomUUID(), membership.tenantId(), actor, "CREATE_JOB", id.toString(), now);
      UUID jobEventId = UUID.randomUUID();
      store.insertOutbox(
          jobEventId,
          membership.tenantId(),
          RecruitmentEvent.JOB_CREATED,
          RecruitmentEvent.VERSION,
          membership.tenantId().value() + "|" + id,
          write(event(jobEventId, RecruitmentEvent.JOB_CREATED, membership.tenantId(), id, "CREATED", now)),
          now);
      store.saveIdempotency(
          membership.tenantId(), actor, "CREATE_JOB", key.value(), new RecruitmentStore.StoredResponse(fingerprint, 201, body), now);
      metrics.record("create_job", "created");
      return new IdempotentResponse(201, body);
    });
  }

  public IdempotentResponse apply(ActorId actor, IdempotencyKey key, UUID jobId, String candidateCode) {
    CandidateCode candidate = CandidateCode.parse(candidateCode);
    String fingerprint = RequestFingerprint.of("APPLY\n" + jobId + "\n" + candidate.value());
    return unitOfWork.call(() -> {
      Membership membership = membership(actor);
      AccessRules.requireApply(membership.role());
      IdempotentResponse replay = replay(membership.tenantId(), actor, "APPLY", key.value(), fingerprint);
      if (replay != null) {
        metrics.record("apply", "replay");
        return replay;
      }
      if (!store.jobExists(membership.tenantId(), jobId)) {
        throw new RecruitmentException(RecruitmentException.Kind.NOT_FOUND, "Job was not found");
      }
      if (!store.candidateExists(membership.tenantId(), candidate)) {
        throw new RecruitmentException(RecruitmentException.Kind.NOT_FOUND, "Candidate was not found");
      }
      store.lockTenant(membership.tenantId());
      if (store.countApplications(membership.tenantId(), null) >= store.maxApplications(membership.tenantId())) {
        throw new RecruitmentException(RecruitmentException.Kind.QUOTA_EXCEEDED, "Tenant application quota is exhausted");
      }
      Instant now = clock.instant();
      UUID id = UUID.randomUUID();
      RecruitmentStore.ApplicationRow row = new RecruitmentStore.ApplicationRow(
          membership.tenantId(),
          id,
          jobId,
          candidate,
          ApplicationStatus.APPLIED,
          1,
          now,
          now);
      try {
        store.insertApplication(row);
      } catch (DataIntegrityViolationException ex) {
        throw new RecruitmentException(RecruitmentException.Kind.CONFLICT, "Candidate already applied to this job");
      }
      store.insertHistory(
          membership.tenantId(), UUID.randomUUID(), id, null, ApplicationStatus.APPLIED, actor, 1, now);
      RecruitmentView.ApplicationView view = toView(row);
      String body = write(view);
      store.insertAudit(UUID.randomUUID(), membership.tenantId(), actor, "APPLY", id.toString(), now);
      UUID applyEventId = UUID.randomUUID();
      store.insertOutbox(
          applyEventId,
          membership.tenantId(),
          RecruitmentEvent.APPLICATION_STATUS_CHANGED,
          RecruitmentEvent.VERSION,
          membership.tenantId().value() + "|" + id,
          write(event(
              applyEventId,
              RecruitmentEvent.APPLICATION_STATUS_CHANGED,
              membership.tenantId(),
              id,
              ApplicationStatus.APPLIED.name(),
              now)),
          now);
      store.saveIdempotency(
          membership.tenantId(), actor, "APPLY", key.value(), new RecruitmentStore.StoredResponse(fingerprint, 201, body), now);
      metrics.record("apply", "created");
      return new IdempotentResponse(201, body);
    });
  }

  public RecruitmentView.ApplicationPage list(ActorId actor, String cursor, String status, Integer limit) {
    Membership membership = membership(actor);
    AccessRules.canRead(membership.role());
    int pageSize = limit == null ? 10 : limit;
    if (pageSize < 1 || pageSize > 50) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Limit must be between 1 and 50");
    }
    ApplicationStatus parsedStatus = status == null || status.isBlank() ? null : ApplicationStatus.parse(status);
    ApplicationCursor parsedCursor = cursor == null || cursor.isBlank() ? null : ApplicationCursor.parse(cursor);
    List<RecruitmentStore.ApplicationRow> rows =
        store.listApplications(membership.tenantId(), parsedStatus, parsedCursor, pageSize + 1);
    String next = null;
    if (rows.size() > pageSize) {
      RecruitmentStore.ApplicationRow last = rows.get(pageSize - 1);
      next = new ApplicationCursor(last.createdAt(), last.id()).encode();
      rows = rows.subList(0, pageSize);
    }
    List<RecruitmentView.ApplicationView> items = new ArrayList<>();
    for (RecruitmentStore.ApplicationRow row : rows) {
      items.add(toView(row));
    }
    return new RecruitmentView.ApplicationPage(
        items, next, store.countApplications(membership.tenantId(), parsedStatus), pageSize);
  }

  public RecruitmentView.ApplicationView changeStatus(
      ActorId actor, UUID applicationId, IfMatchVersion ifMatch, String status) {
    ApplicationStatus to = ApplicationStatus.parse(status);
    return unitOfWork.call(() -> {
      Membership membership = membership(actor);
      RecruitmentStore.ApplicationRow current = store.lockApplication(membership.tenantId(), applicationId)
          .orElseThrow(() -> new RecruitmentException(RecruitmentException.Kind.NOT_FOUND, "Application was not found"));
      if (current.version() != ifMatch.value()) {
        throw new RecruitmentException(RecruitmentException.Kind.STALE_VERSION, "Application version is stale");
      }
      AccessRules.requireTransition(membership.role(), current.status(), to);
      Instant now = clock.instant();
      if (!store.updateStatus(membership.tenantId(), applicationId, current.status(), to, ifMatch.value(), now)) {
        throw new RecruitmentException(RecruitmentException.Kind.STALE_VERSION, "Application version is stale");
      }
      long nextVersion = ifMatch.value() + 1;
      store.insertHistory(
          membership.tenantId(), UUID.randomUUID(), applicationId, current.status(), to, actor, nextVersion, now);
      store.insertAudit(UUID.randomUUID(), membership.tenantId(), actor, "CHANGE_STATUS", applicationId.toString(), now);
      UUID statusEventId = UUID.randomUUID();
      store.insertOutbox(
          statusEventId,
          membership.tenantId(),
          RecruitmentEvent.APPLICATION_STATUS_CHANGED,
          RecruitmentEvent.VERSION,
          membership.tenantId().value() + "|" + applicationId,
          write(event(
              statusEventId,
              RecruitmentEvent.APPLICATION_STATUS_CHANGED,
              membership.tenantId(),
              applicationId,
              to.name(),
              now)),
          now);
      metrics.record("change_status", "updated");
      return new RecruitmentView.ApplicationView(
          applicationId,
          current.jobId(),
          current.candidateCode().value(),
          to.name(),
          nextVersion,
          current.createdAt(),
          now);
    });
  }

  public RecruitmentView.HistoryView history(ActorId actor, UUID applicationId) {
    Membership membership = membership(actor);
    store.findApplication(membership.tenantId(), applicationId)
        .orElseThrow(() -> new RecruitmentException(RecruitmentException.Kind.NOT_FOUND, "Application was not found"));
    return new RecruitmentView.HistoryView(applicationId, store.listHistory(membership.tenantId(), applicationId));
  }

  public RecruitmentView.AuditPage audit(ActorId actor, Integer limit) {
    Membership membership = membership(actor);
    AccessRules.requireReadAudit(membership.role());
    int pageSize = limit == null ? 20 : limit;
    if (pageSize < 1 || pageSize > 50) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Limit must be between 1 and 50");
    }
    return new RecruitmentView.AuditPage(store.listAudit(membership.tenantId(), pageSize));
  }

  public RecruitmentView.RetentionResult retain(ActorId actor) {
    return unitOfWork.call(() -> {
      Membership membership = membership(actor);
      AccessRules.requireRetain(membership.role());
      Instant cutoff = clock.instant().minus(rejectedAfter);
      List<RecruitmentStore.ApplicationRow> due = store.findRejectedBefore(membership.tenantId(), cutoff, 50);
      Instant now = clock.instant();
      for (RecruitmentStore.ApplicationRow row : due) {
        store.deleteHistory(membership.tenantId(), row.id());
        store.deleteApplication(membership.tenantId(), row.id());
        store.insertAudit(UUID.randomUUID(), membership.tenantId(), actor, "RETAIN", row.id().toString(), now);
      }
      metrics.record("retain", "deleted");
      return new RecruitmentView.RetentionResult(due.size());
    });
  }

  public RecruitmentView.Diagnostics diagnostics(ActorId actor) {
    Membership membership = membership(actor);
    AccessRules.requireReadAudit(membership.role());
    return new RecruitmentView.Diagnostics(
        store.jobCount(), store.applicationCount(), store.unpublishedCount(), store.notificationCount());
  }

  private Membership membership(ActorId actor) {
    RecruitmentStore.Membership row = store.findMembership(actor)
        .orElseThrow(() -> new RecruitmentException(RecruitmentException.Kind.FORBIDDEN, "Actor is not a tenant member"));
    return new Membership(row.tenantId(), row.role());
  }

  private IdempotentResponse replay(
      TenantId tenantId, ActorId actor, String action, String key, String fingerprint) {
    return store.findIdempotency(tenantId, actor, action, key)
        .map(stored -> {
          if (!stored.requestHash().equals(fingerprint)) {
            throw new RecruitmentException(
                RecruitmentException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
          }
          return new IdempotentResponse(stored.status(), stored.body());
        })
        .orElse(null);
  }

  private Map<String, Object> event(
      UUID eventId, String type, TenantId tenantId, UUID aggregateId, String status, Instant now) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("eventId", eventId.toString());
    payload.put("eventType", type);
    payload.put("eventVersion", RecruitmentEvent.VERSION);
    payload.put("tenantId", tenantId.value());
    payload.put("applicationId", aggregateId.toString());
    payload.put("status", status);
    payload.put("occurredAt", now.toString());
    return payload;
  }

  private RecruitmentView.ApplicationView toView(RecruitmentStore.ApplicationRow row) {
    return new RecruitmentView.ApplicationView(
        row.id(),
        row.jobId(),
        row.candidateCode().value(),
        row.status().name(),
        row.version(),
        row.createdAt(),
        row.updatedAt());
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON write failed", ex);
    }
  }

  private record Membership(TenantId tenantId, Role role) {}
}
