package io.github.systemsdesignchallenger.recruitment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void pipelineAllowsForwardAndRejectOnly() {
    assertTrue(Pipeline.allowed(ApplicationStatus.APPLIED, ApplicationStatus.REVIEW));
    assertTrue(Pipeline.allowed(ApplicationStatus.OFFER, ApplicationStatus.HIRED));
    assertFalse(Pipeline.allowed(ApplicationStatus.APPLIED, ApplicationStatus.HIRED));
    assertFalse(Pipeline.allowed(ApplicationStatus.HIRED, ApplicationStatus.REJECTED));
    assertTrue(ApplicationStatus.REJECTED.terminal());
    RecruitmentException ex = assertThrows(
        RecruitmentException.class,
        () -> Pipeline.require(ApplicationStatus.REVIEW, ApplicationStatus.OFFER));
    assertEquals(RecruitmentException.Kind.ILLEGAL_TRANSITION, ex.kind());
  }

  @Test
  void rolesHaveScopedPipelinePermissions() {
    assertTrue(AccessRules.canCreateJob(Role.RECRUITER));
    assertFalse(AccessRules.canCreateJob(Role.HIRING_MANAGER));
    assertTrue(AccessRules.canTransition(Role.RECRUITER, ApplicationStatus.APPLIED, ApplicationStatus.REVIEW));
    assertFalse(AccessRules.canTransition(Role.RECRUITER, ApplicationStatus.OFFER, ApplicationStatus.HIRED));
    assertTrue(AccessRules.canTransition(Role.HIRING_MANAGER, ApplicationStatus.OFFER, ApplicationStatus.HIRED));
    assertFalse(AccessRules.canTransition(Role.HIRING_MANAGER, ApplicationStatus.APPLIED, ApplicationStatus.REVIEW));
    assertTrue(AccessRules.canTransition(Role.TENANT_ADMIN, ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED));
    assertTrue(AccessRules.canReadAudit(Role.TENANT_ADMIN));
    assertFalse(AccessRules.canReadAudit(Role.RECRUITER));
    assertThrows(
        RecruitmentException.class,
        () -> AccessRules.requireTransition(Role.RECRUITER, ApplicationStatus.OFFER, ApplicationStatus.HIRED));
    AccessRules.requireCreateJob(Role.TENANT_ADMIN);
    AccessRules.requireApply(Role.RECRUITER);
    AccessRules.requireReadAudit(Role.TENANT_ADMIN);
    AccessRules.requireRetain(Role.TENANT_ADMIN);
    assertThrows(RecruitmentException.class, () -> AccessRules.requireApply(Role.HIRING_MANAGER));
  }

  @Test
  void identifiersCursorAndIfMatchAreValidated() {
    assertEquals("tenant-north", TenantId.parse("tenant-north").value());
    assertEquals("recruiter-north", ActorId.parse("recruiter-north").value());
    assertEquals("cand-north-01", CandidateCode.parse("cand-north-01").value());
    assertEquals("synthetic-backend", JobTitle.parse("synthetic-backend").value());
    assertEquals("apply-key-1", IdempotencyKey.parse("apply-key-1").value());
    assertEquals(ApplicationStatus.REVIEW, ApplicationStatus.parse("REVIEW"));
    assertEquals(Role.HIRING_MANAGER, Role.parse("HIRING_MANAGER"));
    assertEquals(3, IfMatchVersion.parse("\"3\"").value());
    ApplicationCursor cursor = new ApplicationCursor(
        Instant.parse("2026-12-29T12:00:00Z"), UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
    assertEquals(cursor, ApplicationCursor.parse(cursor.encode()));
    assertEquals(64, RequestFingerprint.of("APPLY").length());
    assertEquals("application.status_changed", RecruitmentEvent.APPLICATION_STATUS_CHANGED);
    assertThrows(RecruitmentException.class, () -> TenantId.parse("Tenant"));
    assertThrows(RecruitmentException.class, () -> ActorId.parse(""));
    assertThrows(RecruitmentException.class, () -> CandidateCode.parse("x"));
    assertThrows(RecruitmentException.class, () -> JobTitle.parse("Bad Title"));
    assertThrows(RecruitmentException.class, () -> IdempotencyKey.parse("short"));
    assertThrows(RecruitmentException.class, () -> ApplicationStatus.parse("RANKED"));
    assertThrows(RecruitmentException.class, () -> Role.parse("OWNER"));
    assertThrows(RecruitmentException.class, () -> IfMatchVersion.parse("0"));
    assertThrows(RecruitmentException.class, () -> IfMatchVersion.parse("abc"));
    assertThrows(RecruitmentException.class, () -> ApplicationCursor.parse("not-a-cursor"));
    RecruitmentException missing = new RecruitmentException(RecruitmentException.Kind.NOT_FOUND, "missing");
    assertEquals(RecruitmentException.Kind.NOT_FOUND, missing.kind());
  }
}
