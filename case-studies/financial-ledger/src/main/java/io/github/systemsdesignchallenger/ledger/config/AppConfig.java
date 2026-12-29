package io.github.systemsdesignchallenger.ledger.config;

import io.github.systemsdesignchallenger.ledger.adapters.out.metrics.MicrometerLedgerMetrics;
import io.github.systemsdesignchallenger.ledger.adapters.out.postgres.JdbcLedgerStore;
import io.github.systemsdesignchallenger.ledger.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.ledger.application.LedgerMetrics;
import io.github.systemsdesignchallenger.ledger.application.LedgerService;
import io.github.systemsdesignchallenger.ledger.application.RollbackSwitch;
import io.github.systemsdesignchallenger.ledger.application.port.LedgerStore;
import io.github.systemsdesignchallenger.ledger.application.port.UnitOfWork;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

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
  LedgerStore ledgerStore(JdbcClient jdbcClient) {
    return new JdbcLedgerStore(jdbcClient);
  }

  @Bean
  LedgerMetrics ledgerMetrics(MeterRegistry registry) {
    return new MicrometerLedgerMetrics(registry);
  }

  @Bean
  RollbackSwitch rollbackSwitch() {
    return new RollbackSwitch();
  }

  @Bean
  LedgerService ledgerService(
      LedgerStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      LedgerMetrics metrics,
      RollbackSwitch rollbackSwitch) {
    return new LedgerService(store, unitOfWork, clock, mapper, metrics, rollbackSwitch);
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Financial ledger")
            .version("v1")
            .description("Local study API. Amounts are synthetic minor units. Not a financial product."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
