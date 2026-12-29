package io.github.systemsdesignchallenger.mcp.adapters.out.postgres;

import io.github.systemsdesignchallenger.mcp.application.port.TicketStore;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.TicketStatus;
import java.sql.Array;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcTicketStore implements TicketStore {
  private final JdbcClient jdbc;

  public JdbcTicketStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<TicketRecord> listAuthorized(TenantId tenantId, String principal) {
    return jdbc.sql("""
            SELECT * FROM tickets
            WHERE tenant_id = :tenant AND :principal = ANY (acl)
            ORDER BY id
            """)
        .param("tenant", tenantId.value())
        .param("principal", principal)
        .query(this::mapTicket)
        .list();
  }

  @Override
  public Optional<TicketRecord> find(TenantId tenantId, String ticketId) {
    return jdbc.sql("SELECT * FROM tickets WHERE tenant_id = :tenant AND id = :id")
        .param("tenant", tenantId.value())
        .param("id", ticketId)
        .query(this::mapTicket)
        .optional();
  }

  @Override
  public boolean applyStatus(
      TenantId tenantId, String ticketId, TicketStatus next, long expectedVersion, Instant updatedAt) {
    int updated = jdbc.sql("""
            UPDATE tickets
            SET status = :status, version = version + 1, updated_at = :updated
            WHERE tenant_id = :tenant AND id = :id AND version = :version
            """)
        .param("status", next.name())
        .param("updated", Timestamp.from(updatedAt))
        .param("tenant", tenantId.value())
        .param("id", ticketId)
        .param("version", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public void insertAction(ActionRecord action) {
    jdbc.sql("""
            INSERT INTO actions (
              id, tenant_id, principal, tool_name, args_json, args_hash, ticket_id, expected_version, status, created_at)
            VALUES (:id, :tenant, :principal, :tool, :args, :hash, :ticket, :version, :status, :created)
            """)
        .param("id", action.id())
        .param("tenant", action.tenantId().value())
        .param("principal", action.principal())
        .param("tool", action.toolName())
        .param("args", action.argsJson())
        .param("hash", action.argsHash())
        .param("ticket", action.ticketId())
        .param("version", action.expectedVersion())
        .param("status", action.status())
        .param("created", Timestamp.from(action.createdAt()))
        .update();
  }

  @Override
  public Optional<ActionRecord> findAction(UUID actionId) {
    return jdbc.sql("SELECT * FROM actions WHERE id = :id")
        .param("id", actionId)
        .query((rs, row) -> new ActionRecord(
            rs.getObject("id", UUID.class),
            TenantId.parse(rs.getString("tenant_id")),
            rs.getString("principal"),
            rs.getString("tool_name"),
            rs.getString("args_json"),
            rs.getString("args_hash"),
            rs.getString("ticket_id"),
            rs.getLong("expected_version"),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant()))
        .optional();
  }

  @Override
  public void markAction(UUID actionId, String status) {
    jdbc.sql("UPDATE actions SET status = :status WHERE id = :id")
        .param("status", status)
        .param("id", actionId)
        .update();
  }

  @Override
  public void insertApproval(ApprovalRecord approval) {
    jdbc.sql("""
            INSERT INTO approvals (action_id, tenant_id, principal, tool_name, args_hash, expires_at, used_at, created_at)
            VALUES (:id, :tenant, :principal, :tool, :hash, :expires, NULL, :created)
            """)
        .param("id", approval.actionId())
        .param("tenant", approval.tenantId().value())
        .param("principal", approval.principal())
        .param("tool", approval.toolName())
        .param("hash", approval.argsHash())
        .param("expires", Timestamp.from(approval.expiresAt()))
        .param("created", Timestamp.from(approval.createdAt()))
        .update();
  }

  @Override
  public Optional<ApprovalRecord> findApproval(UUID actionId) {
    return jdbc.sql("SELECT * FROM approvals WHERE action_id = :id")
        .param("id", actionId)
        .query((rs, row) -> {
          Timestamp used = rs.getTimestamp("used_at");
          return new ApprovalRecord(
              rs.getObject("action_id", UUID.class),
              TenantId.parse(rs.getString("tenant_id")),
              rs.getString("principal"),
              rs.getString("tool_name"),
              rs.getString("args_hash"),
              rs.getTimestamp("expires_at").toInstant(),
              used == null ? null : used.toInstant(),
              rs.getTimestamp("created_at").toInstant());
        })
        .optional();
  }

  @Override
  public boolean consumeApproval(UUID actionId, Instant usedAt) {
    int updated = jdbc.sql("""
            UPDATE approvals
            SET used_at = :used
            WHERE action_id = :id AND used_at IS NULL AND expires_at > :used
            """)
        .param("used", Timestamp.from(usedAt))
        .param("id", actionId)
        .update();
    return updated == 1;
  }

  @Override
  public void insertAudit(AuditRecord audit) {
    jdbc.sql("""
            INSERT INTO audit_events (id, tenant_id, actor, action, outcome, args_hash, created_at)
            VALUES (:id, :tenant, :actor, :action, :outcome, :hash, :created)
            """)
        .param("id", audit.id())
        .param("tenant", audit.tenantId().value())
        .param("actor", audit.actor())
        .param("action", audit.action())
        .param("outcome", audit.outcome())
        .param("hash", audit.argsHash())
        .param("created", Timestamp.from(audit.createdAt()))
        .update();
  }

  @Override
  public List<AuditRecord> recentAudit(TenantId tenantId, int limit) {
    return jdbc.sql("""
            SELECT * FROM audit_events
            WHERE tenant_id = :tenant
            ORDER BY created_at DESC
            LIMIT :limit
            """)
        .param("tenant", tenantId.value())
        .param("limit", limit)
        .query((rs, row) -> new AuditRecord(
            rs.getObject("id", UUID.class),
            TenantId.parse(rs.getString("tenant_id")),
            rs.getString("actor"),
            rs.getString("action"),
            rs.getString("outcome"),
            rs.getString("args_hash"),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public int countTickets() {
    return jdbc.sql("SELECT COUNT(*) FROM tickets").query(Integer.class).single();
  }

  @Override
  public int countActions() {
    return jdbc.sql("SELECT COUNT(*) FROM actions").query(Integer.class).single();
  }

  @Override
  public int countApprovals() {
    return jdbc.sql("SELECT COUNT(*) FROM approvals").query(Integer.class).single();
  }

  private TicketRecord mapTicket(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    Array acl = rs.getArray("acl");
    String[] values = acl == null ? new String[0] : (String[]) acl.getArray();
    return new TicketRecord(
        TenantId.parse(rs.getString("tenant_id")),
        rs.getString("id"),
        rs.getString("title"),
        TicketStatus.parse(rs.getString("status")),
        rs.getLong("version"),
        Arrays.asList(values));
  }
}
