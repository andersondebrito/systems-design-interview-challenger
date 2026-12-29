package io.github.systemsdesignchallenger.mcp.adapters.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.mcp.adapters.in.security.SecurityConfig;
import io.github.systemsdesignchallenger.mcp.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.mcp.application.AgentService;
import io.github.systemsdesignchallenger.mcp.application.McpView;
import io.github.systemsdesignchallenger.mcp.config.AppProperties;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = McpController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, ApiExceptionHandler.class, CorrelationIdFilter.class, TenantDirectory.class})
@EnableConfigurationProperties(AppProperties.class)
class McpApiWebTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AgentService agent;

  @Test
  void ticketsRequireAuthentication() throws Exception {
    mockMvc.perform(get("/api/v1/tickets")).andExpect(status().isUnauthorized());
  }

  @Test
  void readerCannotApprove() throws Exception {
    mockMvc.perform(post("/api/v1/approvals")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"actionId\":\"11111111-1111-1111-1111-111111111111\"}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void runReturnsProposedArguments() throws Exception {
    UUID actionId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    when(agent.run(eq(TenantId.parse("tenant-north")), eq("admin-north"), eq("propose status for north-1")))
        .thenReturn(new McpView.AgentRunResponse(
            "fake-deterministic",
            "propose_ticket_status_change",
            Map.of("ticketId", "north-1"),
            "proposed",
            true,
            actionId,
            false));
    mockMvc.perform(post("/api/v1/agent/runs")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .header("X-Tenant-Id", "tenant-south")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"prompt\":\"propose status for north-1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalRequired").value(true))
        .andExpect(jsonPath("$.proposedArguments.ticketId").value("north-1"));
  }

  @Test
  void applyMapsForbiddenApproval() throws Exception {
    when(agent.apply(any(), any(), any(), any()))
        .thenThrow(new McpException(McpException.Kind.FORBIDDEN, "Approval is missing or expired"));
    mockMvc.perform(post("/api/v1/actions/11111111-1111-1111-1111-111111111111/apply")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticketId\":\"north-1\",\"status\":\"IN_PROGRESS\",\"expectedVersion\":1}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.detail").value("Approval is missing or expired"));
  }

  @Test
  void listTicketsUsesAuthenticatedTenant() throws Exception {
    when(agent.listTickets(TenantId.parse("tenant-north"), "reader-north"))
        .thenReturn(List.of(new McpView.TicketView("north-1", "Synthetic north ticket", "OPEN", 1)));
    mockMvc.perform(get("/api/v1/tickets")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .header("X-Tenant-Id", "tenant-south"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value("north-1"));
  }
}
