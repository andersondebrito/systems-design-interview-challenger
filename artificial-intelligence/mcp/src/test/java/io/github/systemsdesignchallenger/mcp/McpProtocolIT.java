package io.github.systemsdesignchallenger.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.InitializeResult;
import io.modelcontextprotocol.spec.McpSchema.ListToolsResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class McpProtocolIT {
  @Container
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  private McpSyncClient client;

  @BeforeEach
  void startClient() throws Exception {
    Path jar = Path.of("target/mcp.jar");
    assertTrue(Files.isRegularFile(jar), "Packaged mcp.jar is required for the stdio protocol IT");
    resetDatabase();
    Map<String, String> env = new HashMap<>(System.getenv());
    env.put("MCP_MODE", "stdio");
    env.put("MCP_PRINCIPAL", "admin-north");
    env.put("MCP_TENANT", "tenant-north");
    env.put("MCP_ROLE", "ADMIN");
    env.put("POSTGRES_HOST", postgres.getHost());
    env.put("POSTGRES_PORT", Integer.toString(postgres.getMappedPort(5432)));
    env.put("POSTGRES_DB", postgres.getDatabaseName());
    env.put("POSTGRES_USER", postgres.getUsername());
    env.put("POSTGRES_PASSWORD", postgres.getPassword());
    env.put("MCP_ADMIN_NORTH_PASSWORD", "test-admin-north-password");
    env.put("MCP_OWNER_NORTH_PASSWORD", "test-owner-north-password");
    env.put("MCP_READER_NORTH_PASSWORD", "test-reader-north-password");
    env.put("MCP_ADMIN_SOUTH_PASSWORD", "test-admin-south-password");
    env.put("MCP_READER_SOUTH_PASSWORD", "test-reader-south-password");
    env.put("MCP_OPERATOR_PASSWORD", "test-operator-password");
    String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    ServerParameters params = ServerParameters.builder(java)
        .args("-jar", jar.toAbsolutePath().toString())
        .env(env)
        .build();
    client = McpClient.sync(new StdioClientTransport(params, McpJsonDefaults.getMapper()))
        .requestTimeout(Duration.ofSeconds(30))
        .initializationTimeout(Duration.ofSeconds(45))
        .build();
  }

  @AfterEach
  void stopClient() {
    if (client != null) {
      client.closeGracefully();
    }
  }

  @Test
  void handshakeDiscoversToolsAndEnforcesApproval() throws Exception {
    InitializeResult initialized = client.initialize();
    assertFalse(initialized.protocolVersion().isBlank());
    ListToolsResult tools = client.listTools();
    List<String> names = tools.tools().stream().map(tool -> tool.name()).toList();
    assertTrue(names.containsAll(List.of(
        "list_synthetic_tickets", "propose_ticket_status_change", "apply_ticket_status_change")));

    CallToolResult listed = client.callTool(CallToolRequest.builder("list_synthetic_tickets").build());
    assertFalse(Boolean.TRUE.equals(listed.isError()));
    assertTrue(text(listed).contains("north-1"));
    assertFalse(text(listed).contains("south-1"));

    CallToolResult denied = client.callTool(CallToolRequest.builder("apply_ticket_status_change")
        .arguments(Map.of(
            "ticketId", "north-1",
            "status", "IN_PROGRESS",
            "expectedVersion", 1,
            "actionId", UUID.randomUUID().toString()))
        .build());
    assertTrue(Boolean.TRUE.equals(denied.isError()));

    CallToolResult proposed = client.callTool(CallToolRequest.builder("propose_ticket_status_change")
        .arguments(Map.of("ticketId", "north-1", "status", "IN_PROGRESS", "expectedVersion", 1))
        .build());
    assertFalse(Boolean.TRUE.equals(proposed.isError()));
    String actionId = actionId(text(proposed));
    insertApproval(actionId);

    CallToolResult applied = client.callTool(CallToolRequest.builder("apply_ticket_status_change")
        .arguments(Map.of(
            "ticketId", "north-1",
            "status", "IN_PROGRESS",
            "expectedVersion", 1,
            "actionId", actionId))
        .build());
    assertFalse(Boolean.TRUE.equals(applied.isError()));
    assertTrue(text(applied).contains("IN_PROGRESS"));

    CallToolResult replay = client.callTool(CallToolRequest.builder("apply_ticket_status_change")
        .arguments(Map.of(
            "ticketId", "north-1",
            "status", "IN_PROGRESS",
            "expectedVersion", 1,
            "actionId", actionId))
        .build());
    assertTrue(Boolean.TRUE.equals(replay.isError()));
    assertTrue(auditCount() > 0);
  }

  @Test
  void unknownToolFailsClosed() {
    client.initialize();
    try {
      CallToolResult result = client.callTool(CallToolRequest.builder("shell").arguments(Map.of()).build());
      assertTrue(Boolean.TRUE.equals(result.isError()));
    } catch (RuntimeException ex) {
      assertTrue(ex.getMessage() == null || !ex.getMessage().isBlank());
    }
  }

  private static String text(CallToolResult result) {
    return result.content().stream()
        .filter(TextContent.class::isInstance)
        .map(content -> ((TextContent) content).text())
        .findFirst()
        .orElse("");
  }

  private static String actionId(String body) {
    int start = body.indexOf("actionId=") + "actionId=".length();
    int end = body.indexOf(' ', start);
    return body.substring(start, end < 0 ? body.length() : end);
  }

  private void resetDatabase() throws Exception {
    try (Connection connection = connection()) {
      connection.createStatement().execute("DELETE FROM audit_events");
      connection.createStatement().execute("DELETE FROM approvals");
      connection.createStatement().execute("DELETE FROM actions");
      connection.createStatement().execute("UPDATE tickets SET status = 'OPEN', version = 1");
    } catch (Exception ignored) {
      // First start has no schema until the stdio server runs Flyway.
    }
  }

  private void insertApproval(String actionId) throws Exception {
    try (Connection connection = connection();
        PreparedStatement action = connection.prepareStatement(
            "SELECT tenant_id, principal, tool_name, args_hash FROM actions WHERE id = ?")) {
      action.setObject(1, UUID.fromString(actionId));
      try (ResultSet rs = action.executeQuery()) {
        assertTrue(rs.next());
        try (PreparedStatement insert = connection.prepareStatement("""
            INSERT INTO approvals (action_id, tenant_id, principal, tool_name, args_hash, expires_at, used_at, created_at)
            VALUES (?, ?, ?, ?, ?, now() + interval '5 minutes', NULL, now())
            """)) {
          insert.setObject(1, UUID.fromString(actionId));
          insert.setString(2, rs.getString("tenant_id"));
          insert.setString(3, rs.getString("principal"));
          insert.setString(4, rs.getString("tool_name"));
          insert.setString(5, rs.getString("args_hash"));
          insert.executeUpdate();
        }
      }
    }
  }

  private int auditCount() throws Exception {
    try (Connection connection = connection();
        ResultSet rs = connection.createStatement().executeQuery("SELECT COUNT(*) FROM audit_events")) {
      assertTrue(rs.next());
      return rs.getInt(1);
    }
  }

  private Connection connection() throws Exception {
    return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }
}
