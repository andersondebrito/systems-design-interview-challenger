package io.github.systemsdesignchallenger.recruitment.application.port;

import io.github.systemsdesignchallenger.recruitment.application.RecruitmentView;
import io.github.systemsdesignchallenger.recruitment.domain.ActorId;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationCursor;
import io.github.systemsdesignchallenger.recruitment.domain.ApplicationStatus;
import io.github.systemsdesignchallenger.recruitment.domain.CandidateCode;
import io.github.systemsdesignchallenger.recruitment.domain.JobTitle;
import io.github.systemsdesignchallenger.recruitment.domain.Role;
import io.github.systemsdesignchallenger.recruitment.domain.TenantId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecruitmentStore {
  record Membership(TenantId tenantId, Role role) {}

  record StoredResponse(String requestHash, int status, String body) {}

  record ApplicationRow(
      TenantId tenantId,
      UUID id,
      UUID jobId,
      CandidateCode candidateCode,
      ApplicationStatus status,
      long version,
      Instant createdAt,
      Instant updatedAt) {}

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  Optional<Membership> findMembership(ActorId actorId);

  void lockTenant(TenantId tenantId);

  int maxApplications(TenantId tenantId);

  int countApplications(TenantId tenantId, ApplicationStatus status);

  void insertJob(TenantId tenantId, UUID id, JobTitle title, ActorId createdBy, Instant now);

  boolean jobExists(TenantId tenantId, UUID jobId);

  boolean candidateExists(TenantId tenantId, CandidateCode candidate);

  void insertApplication(ApplicationRow row);

  Optional<ApplicationRow> findApplication(TenantId tenantId, UUID id);

  Optional<ApplicationRow> lockApplication(TenantId tenantId, UUID id);

  boolean updateStatus(
      TenantId tenantId, UUID id, ApplicationStatus from, ApplicationStatus to, long expectedVersion, Instant now);

  List<ApplicationRow> listApplications(
      TenantId tenantId, ApplicationStatus status, ApplicationCursor cursor, int limit);

  void insertHistory(
      TenantId tenantId,
      UUID id,
      UUID applicationId,
      ApplicationStatus from,
      ApplicationStatus to,
      ActorId actorId,
      long version,
      Instant now);

  List<RecruitmentView.HistoryEntry> listHistory(TenantId tenantId, UUID applicationId);

  Optional<StoredResponse> findIdempotency(TenantId tenantId, ActorId actorId, String action, String key);

  void saveIdempotency(
      TenantId tenantId, ActorId actorId, String action, String key, StoredResponse response, Instant now);

  void insertAudit(UUID id, TenantId tenantId, ActorId actorId, String action, String resourceId, Instant now);

  List<RecruitmentView.AuditEntry> listAudit(TenantId tenantId, int limit);

  void insertOutbox(
      UUID eventId,
      TenantId tenantId,
      String eventType,
      int eventVersion,
      String partitionKey,
      String payload,
      Instant now);

  List<OutboxRecord> claimUnpublished(int batchSize);

  void markPublished(UUID eventId, Instant now);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, Instant now);

  void insertNotification(UUID eventId, TenantId tenantId, UUID applicationId, String status, Instant now);

  int unpublishedCount();

  int jobCount();

  int applicationCount();

  int notificationCount();

  List<ApplicationRow> findRejectedBefore(TenantId tenantId, Instant cutoff, int limit);

  void deleteHistory(TenantId tenantId, UUID applicationId);

  void deleteApplication(TenantId tenantId, UUID applicationId);
}
