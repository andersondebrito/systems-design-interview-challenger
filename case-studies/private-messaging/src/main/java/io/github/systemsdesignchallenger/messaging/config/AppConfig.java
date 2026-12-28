package io.github.systemsdesignchallenger.messaging.config;

import io.github.systemsdesignchallenger.messaging.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.messaging.adapters.out.metrics.MicrometerMessagingMetrics;
import io.github.systemsdesignchallenger.messaging.adapters.out.postgres.JdbcMessagingStore;
import io.github.systemsdesignchallenger.messaging.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.messaging.application.EventPublisher;
import io.github.systemsdesignchallenger.messaging.application.FailSwitch;
import io.github.systemsdesignchallenger.messaging.application.MessagingMetrics;
import io.github.systemsdesignchallenger.messaging.application.MessagingService;
import io.github.systemsdesignchallenger.messaging.application.MessagingStore;
import io.github.systemsdesignchallenger.messaging.application.OutboxRelay;
import io.github.systemsdesignchallenger.messaging.application.ProjectionService;
import io.github.systemsdesignchallenger.messaging.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.messaging.application.UnitOfWork;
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
import org.springframework.kafka.core.KafkaTemplate;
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
  MessagingStore messagingStore(JdbcClient jdbcClient) {
    return new JdbcMessagingStore(jdbcClient);
  }

  @Bean
  MessagingMetrics messagingMetrics(MeterRegistry registry) {
    return new MicrometerMessagingMetrics(registry);
  }

  @Bean
  FailSwitch failSwitch() {
    return new FailSwitch();
  }

  @Bean
  RelayCrashSwitch relayCrashSwitch() {
    return new RelayCrashSwitch();
  }

  @Bean
  MessagingService messagingService(
      MessagingStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      MessagingMetrics metrics,
      FailSwitch failSwitch) {
    return new MessagingService(store, unitOfWork, clock, mapper, metrics, failSwitch);
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      MessagingStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      MessagingMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  ProjectionService projectionService(
      MessagingStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, MessagingMetrics metrics) {
    return new ProjectionService(store, unitOfWork, clock, mapper, metrics);
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Private messaging")
            .version("v1")
            .description("Local study API. Persisted is not delivered. This module does not provide end-to-end encryption."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
