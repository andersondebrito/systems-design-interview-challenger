package io.github.systemsdesignchallenger.analytics.config;

import io.github.systemsdesignchallenger.analytics.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.analytics.adapters.out.metrics.MicrometerAnalyticsMetrics;
import io.github.systemsdesignchallenger.analytics.adapters.out.postgres.JdbcAnalyticsStore;
import io.github.systemsdesignchallenger.analytics.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.analytics.application.AggregationConsumer;
import io.github.systemsdesignchallenger.analytics.application.AnalyticsMetrics;
import io.github.systemsdesignchallenger.analytics.application.ConsumerCrashSwitch;
import io.github.systemsdesignchallenger.analytics.application.EventPublisher;
import io.github.systemsdesignchallenger.analytics.application.IngestService;
import io.github.systemsdesignchallenger.analytics.application.OutboxRelay;
import io.github.systemsdesignchallenger.analytics.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.analytics.application.port.AnalyticsStore;
import io.github.systemsdesignchallenger.analytics.application.port.UnitOfWork;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import javax.sql.DataSource;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.kafka.config.TopicBuilder;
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
  AnalyticsStore analyticsStore(JdbcClient jdbcClient) {
    return new JdbcAnalyticsStore(jdbcClient);
  }

  @Bean
  AnalyticsMetrics analyticsMetrics(MeterRegistry registry) {
    return new MicrometerAnalyticsMetrics(registry);
  }

  @Bean
  RelayCrashSwitch relayCrashSwitch() {
    return new RelayCrashSwitch();
  }

  @Bean
  ConsumerCrashSwitch consumerCrashSwitch() {
    return new ConsumerCrashSwitch();
  }

  @Bean
  IngestService ingestService(
      AnalyticsStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      AnalyticsMetrics metrics,
      AppProperties properties) {
    return new IngestService(store, unitOfWork, clock, mapper, metrics, properties);
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      AnalyticsStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      AnalyticsMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  AggregationConsumer aggregationConsumer(
      AnalyticsStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      AnalyticsMetrics metrics,
      ConsumerCrashSwitch crashSwitch,
      AppProperties properties) {
    return new AggregationConsumer(store, unitOfWork, clock, mapper, metrics, crashSwitch, properties);
  }

  @Bean
  NewTopic analyticsTopic(AppProperties properties) {
    return TopicBuilder.name(properties.kafka().topic()).partitions(3).replicas(1).build();
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Event ingestion and analytics")
            .version("v1")
            .description("Local study API. Events are synthetic. No PII or arbitrary payloads."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
