package io.github.systemsdesignchallenger.mcp.adapters.in.web;

import io.github.systemsdesignchallenger.mcp.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.mcp.application.AgentService;
import io.github.systemsdesignchallenger.mcp.application.McpView;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
public class McpController {
  private final AgentService agent;
  private final TenantDirectory tenants;

  public McpController(AgentService agent, TenantDirectory tenants) {
    this.agent = agent;
    this.tenants = tenants;
  }

  @GetMapping("/api/v1/tickets")
  List<McpView.TicketView> tickets(Principal principal) {
    return agent.listTickets(tenant(principal), principal.getName());
  }

  @PostMapping("/api/v1/agent/runs")
  McpView.AgentRunResponse run(@Valid @RequestBody AgentRunRequest request, Principal principal) {
    return agent.run(tenant(principal), principal.getName(), request.prompt());
  }

  @PostMapping("/api/v1/approvals")
  McpView.ApprovalView approve(@Valid @RequestBody ApprovalRequest request, Principal principal) {
    return agent.approve(tenant(principal), principal.getName(), role(principal), request.actionId());
  }

  @PostMapping("/api/v1/actions/{id}/apply")
  McpView.ApplyResponse apply(
      @PathVariable UUID id, @Valid @RequestBody ApplyRequest request, Principal principal) {
    return agent.apply(
        tenant(principal),
        principal.getName(),
        id,
        Map.of(
            "ticketId", request.ticketId(),
            "status", request.status(),
            "expectedVersion", Long.toString(request.expectedVersion()),
            "actionId", id.toString()));
  }

  @GetMapping("/api/v1/audit")
  List<McpView.AuditView> audit(Principal principal) {
    return agent.audit(tenant(principal));
  }

  @GetMapping("/api/v1/ops/diagnostics")
  McpView.DiagnosticsResponse diagnostics() {
    return agent.diagnostics();
  }

  private TenantId tenant(Principal principal) {
    return tenants.tenantOf(principal.getName());
  }

  private String role(Principal principal) {
    return tenants.roleOf(principal.getName());
  }

  public record AgentRunRequest(@NotBlank @Size(max = 500) String prompt) {}

  public record ApprovalRequest(@NotNull UUID actionId) {}

  public record ApplyRequest(
      @NotBlank @Size(max = 32) String ticketId,
      @NotBlank @Size(max = 16) String status,
      long expectedVersion) {}
}
