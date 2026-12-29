package io.github.systemsdesignchallenger.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(classes = McpApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class McpIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JdbcClient jdbc;

  @BeforeEach
  void reset() {
    jdbc.sql("DELETE FROM audit_events").update();
    jdbc.sql("DELETE FROM approvals").update();
    jdbc.sql("DELETE FROM actions").update();
    jdbc.sql("UPDATE tickets SET status = 'OPEN', version = 1").update();
    jdbc.sql("UPDATE tickets SET acl = ARRAY['admin-north', 'owner-north', 'reader-north'] WHERE id = 'north-1'")
        .update();
  }

  @Test
  void listIsScopedAndApplyWithoutApprovalIsDenied() throws Exception {
    MvcResult listed = mockMvc.perform(get("/api/v1/tickets")
            .with(httpBasic("reader-north", "test-reader-north-password"))
            .header("X-Tenant-Id", "tenant-south"))
        .andExpect(status().isOk())
        .andReturn();
    List<String> ids = JsonPath.read(listed.getResponse().getContentAsString(), "$[*].id");
    assertTrue(ids.contains("north-1"));
    assertTrue(ids.stream().noneMatch(id -> id.equals("north-secret") || id.equals("south-1")));

    MvcResult proposed = mockMvc.perform(post("/api/v1/agent/runs")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"prompt\":\"propose status for north-1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalRequired").value(true))
        .andReturn();
    String actionId = JsonPath.read(proposed.getResponse().getContentAsString(), "$.actionId");
    mockMvc.perform(post("/api/v1/actions/" + actionId + "/apply")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticketId\":\"north-1\",\"status\":\"IN_PROGRESS\",\"expectedVersion\":1}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void approvedExactMutationSucceedsAndReplayIsDenied() throws Exception {
    String actionId = propose("admin-north", "test-admin-north-password");
    mockMvc.perform(post("/api/v1/approvals")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"actionId\":\"" + actionId + "\"}"))
        .andExpect(status().isOk());
    mockMvc.perform(post("/api/v1/actions/" + actionId + "/apply")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticketId\":\"north-1\",\"status\":\"DONE\",\"expectedVersion\":1}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/actions/" + actionId + "/apply")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticketId\":\"north-1\",\"status\":\"IN_PROGRESS\",\"expectedVersion\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    mockMvc.perform(post("/api/v1/actions/" + actionId + "/apply")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"ticketId\":\"north-1\",\"status\":\"IN_PROGRESS\",\"expectedVersion\":1}"))
        .andExpect(status().isConflict());
    mockMvc.perform(get("/api/v1/audit").with(httpBasic("admin-north", "test-admin-north-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].action").exists());
  }

  @Test
  void southReaderCannotSeeNorthTickets() throws Exception {
    mockMvc.perform(get("/api/v1/tickets").with(httpBasic("reader-south", "test-reader-south-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value("south-1"))
        .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void concurrentApplyAllowsOneWinner() throws Exception {
    String actionId = propose("admin-north", "test-admin-north-password");
    mockMvc.perform(post("/api/v1/approvals")
            .with(httpBasic("admin-north", "test-admin-north-password"))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"actionId\":\"" + actionId + "\"}"))
        .andExpect(status().isOk());
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger successes = new AtomicInteger();
    try {
      Future<?> first = pool.submit(() -> applyOnce(start, actionId, successes));
      Future<?> second = pool.submit(() -> applyOnce(start, actionId, successes));
      start.countDown();
      first.get(10, TimeUnit.SECONDS);
      second.get(10, TimeUnit.SECONDS);
    } finally {
      pool.shutdownNow();
    }
    assertEquals(1, successes.get());
  }

  private String propose(String user, String password) throws Exception {
    MvcResult proposed = mockMvc.perform(post("/api/v1/agent/runs")
            .with(httpBasic(user, password))
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"prompt\":\"propose status for north-1\"}"))
        .andExpect(status().isOk())
        .andReturn();
    return JsonPath.read(proposed.getResponse().getContentAsString(), "$.actionId");
  }

  private void applyOnce(CountDownLatch start, String actionId, AtomicInteger successes) {
    try {
      start.await(5, TimeUnit.SECONDS);
      int status = mockMvc.perform(post("/api/v1/actions/" + actionId + "/apply")
              .with(httpBasic("admin-north", "test-admin-north-password"))
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"ticketId\":\"north-1\",\"status\":\"IN_PROGRESS\",\"expectedVersion\":1}"))
          .andReturn()
          .getResponse()
          .getStatus();
      if (status == 200) {
        successes.incrementAndGet();
      }
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
  }
}
