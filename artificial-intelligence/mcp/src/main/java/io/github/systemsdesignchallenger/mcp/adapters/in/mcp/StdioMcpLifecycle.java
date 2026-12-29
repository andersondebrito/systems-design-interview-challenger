package io.github.systemsdesignchallenger.mcp.adapters.in.mcp;

import io.github.systemsdesignchallenger.mcp.application.TicketTools;
import io.github.systemsdesignchallenger.mcp.config.AppProperties;
import io.github.systemsdesignchallenger.mcp.domain.ActorId;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.modelcontextprotocol.server.McpSyncServer;
import java.util.concurrent.CountDownLatch;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.mcp.mode", havingValue = "stdio")
public final class StdioMcpLifecycle implements SmartLifecycle {
  private final TicketTools tools;
  private final AppProperties properties;
  private final CountDownLatch stopped = new CountDownLatch(1);
  private volatile boolean running;
  private McpSyncServer server;
  private Thread keepAlive;

  public StdioMcpLifecycle(TicketTools tools, AppProperties properties) {
    this.tools = tools;
    this.properties = properties;
  }

  @Override
  public void start() {
    String principal = properties.mcp().principal();
    String tenant = properties.mcp().tenant();
    String role = properties.mcp().role();
    if (blank(principal) || blank(tenant) || blank(role)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Stdio MCP principal, tenant, and role are required");
    }
    server = new TicketMcpServer(tools, TenantId.parse(tenant), ActorId.parse(principal), role).start();
    keepAlive = new Thread(() -> {
      try {
        stopped.await();
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
      }
    }, "mcp-stdio");
    keepAlive.setDaemon(false);
    keepAlive.start();
    running = true;
  }

  @Override
  public void stop() {
    running = false;
    if (server != null) {
      server.close();
    }
    stopped.countDown();
    if (keepAlive != null) {
      keepAlive.interrupt();
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
