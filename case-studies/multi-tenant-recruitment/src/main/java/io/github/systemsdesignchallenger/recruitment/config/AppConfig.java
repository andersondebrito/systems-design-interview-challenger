package io.github.systemsdesignchallenger.recruitment.config;

import io.github.systemsdesignchallenger.recruitment.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.recruitment.adapters.out.metrics.MicrometerRecruitmentMetrics;
import io.github.systemsdesignchallenger.recruitment.adapters.out.postgres.JdbcRecruitmentStore;
import io.github.systemsdesignchallenger.recruitment.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.recruitment.application.EventPublisher;
import io.github.systemsdesignchallenger.recruitment.application.NotificationConsumer;
import io.github.systemsdesignchallenger.recruitment.application.OutboxRelay;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentMetrics;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentService;
import io.github.systemsdesignchallenger.recruitment.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.recruitment.application.port.RecruitmentStore;
import io.github.systemsdesignchallenger.recruitment.application.port.UnitOfWork;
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
  RecruitmentStore recruitmentStore(JdbcClient jdbcClient) {
    return new JdbcRecruitmentStore(jdbcClient);
  }

  @Bean
  RecruitmentMetrics recruitmentMetrics(MeterRegistry registry) {
    return new MicrometerRecruitmentMetrics(registry);
  }

  @Bean
  RelayCrashSwitch relayCrashSwitch() {
    return new RelayCrashSwitch();
  }

  @Bean
  RecruitmentService recruitmentService(
      RecruitmentStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      RecruitmentMetrics metrics,
      AppProperties properties) {
    return new RecruitmentService(store, unitOfWork, clock, mapper, metrics, properties.retention().rejectedAfter());
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      RecruitmentStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      RecruitmentMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  NotificationConsumer notificationConsumer(
      RecruitmentStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, RecruitmentMetrics metrics) {
    return new NotificationConsumer(store, unitOfWork, clock, mapper, metrics);
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Multi-tenant recruitment")
            .version("v1")
            .description("Local study API. Tenants and candidates are synthetic. No ranking or selection."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
