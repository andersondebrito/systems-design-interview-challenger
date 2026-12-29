package io.github.systemsdesignchallenger.recruitment.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class RecruitmentView {
  private RecruitmentView() {}

  public record JobView(UUID id, String title, String createdBy, Instant createdAt) {}

  public record ApplicationView(
      UUID id,
      UUID jobId,
      String candidateCode,
      String status,
      long version,
      Instant createdAt,
      Instant updatedAt) {}

  public record ApplicationPage(
      List<ApplicationView> items, String nextCursor, int tenantCount, int limit) {}

  public record HistoryEntry(
      UUID id, String fromStatus, String toStatus, String actorId, long version, Instant createdAt) {}

  public record HistoryView(UUID applicationId, List<HistoryEntry> entries) {}

  public record AuditEntry(UUID id, String actorId, String action, String resourceId, Instant createdAt) {}

  public record AuditPage(List<AuditEntry> entries) {}

  public record RetentionResult(int deletedApplications) {}

  public record Diagnostics(int jobs, int applications, int unpublishedEvents, int notifications) {}
}
