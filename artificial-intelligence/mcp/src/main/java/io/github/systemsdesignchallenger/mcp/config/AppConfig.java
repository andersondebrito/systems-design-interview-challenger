package io.github.systemsdesignchallenger.mcp.config;

import io.github.systemsdesignchallenger.mcp.adapters.out.metrics.MicrometerMcpMetrics;
import io.github.systemsdesignchallenger.mcp.adapters.out.postgres.JdbcTicketStore;
import io.github.systemsdesignchallenger.mcp.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.mcp.application.AgentService;
import io.github.systemsdesignchallenger.mcp.application.FakePlanner;
import io.github.systemsdesignchallenger.mcp.application.McpMetrics;
import io.github.systemsdesignchallenger.mcp.application.TicketTools;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore;
import io.github.systemsdesignchallenger.mcp.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
public class AppConfig {
  @Bean
  @ConditionalOnMissingBean(Clock.class)
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  JdbcClient jdbcClient(DataSource dataSource) {
    return JdbcClient.create(dataSource);
  }

  @Bean
  PlatformTransactionManager transactionManager(DataSource dataSource) {
    return new JdbcTransactionManager(dataSource);
  }

  @Bean
  UnitOfWork unitOfWork(PlatformTransactionManager transactionManager) {
    return new JdbcUnitOfWork(new TransactionTemplate(transactionManager));
  }

  @Bean
  TicketStore ticketStore(JdbcClient jdbcClient) {
    return new JdbcTicketStore(jdbcClient);
  }

  @Bean
  McpMetrics mcpMetrics(MeterRegistry registry) {
    return new MicrometerMcpMetrics(registry);
  }

  @Bean
  FakePlanner fakePlanner(AppProperties properties) {
    if (!"fake-deterministic".equals(properties.planner().mode())) {
      throw new McpException(McpException.Kind.UNAVAILABLE, "Only the fake-deterministic planner is configured");
    }
    return new FakePlanner();
  }

  @Bean
  TicketTools ticketTools(TicketStore store, UnitOfWork unitOfWork, Clock clock, McpMetrics metrics) {
    return new TicketTools(store, unitOfWork, clock, metrics);
  }

  @Bean
  AgentService agentService(
      TicketStore store,
      UnitOfWork unitOfWork,
      TicketTools tools,
      FakePlanner planner,
      Clock clock,
      McpMetrics metrics,
      AppProperties properties) {
    return new AgentService(store, unitOfWork, tools, planner, clock, metrics, properties);
  }

  @Bean
  @ConditionalOnWebApplication
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("MCP agent")
            .version("v1")
            .description(
                "Local study API. The planner is a deterministic fake. MCP tool transport is stdio, not this HTTP API."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
