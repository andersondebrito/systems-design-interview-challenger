package io.github.systemsdesignchallenger.notifications.config;

import io.github.systemsdesignchallenger.notifications.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.notifications.adapters.out.metrics.MicrometerNotificationMetrics;
import io.github.systemsdesignchallenger.notifications.adapters.out.postgres.JdbcNotificationStore;
import io.github.systemsdesignchallenger.notifications.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.notifications.adapters.out.provider.FakeChannelProvider;
import io.github.systemsdesignchallenger.notifications.application.ChannelProvider;
import io.github.systemsdesignchallenger.notifications.application.DeliveryService;
import io.github.systemsdesignchallenger.notifications.application.EventPublisher;
import io.github.systemsdesignchallenger.notifications.application.NotificationMetrics;
import io.github.systemsdesignchallenger.notifications.application.NotificationService;
import io.github.systemsdesignchallenger.notifications.application.NotificationStore;
import io.github.systemsdesignchallenger.notifications.application.OutboxRelay;
import io.github.systemsdesignchallenger.notifications.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.notifications.application.RetryScheduler;
import io.github.systemsdesignchallenger.notifications.application.UnitOfWork;
import io.github.systemsdesignchallenger.notifications.domain.RetryPolicy;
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
  NotificationStore notificationStore(JdbcClient jdbcClient, ObjectMapper mapper) {
    return new JdbcNotificationStore(jdbcClient, mapper);
  }

  @Bean
  NotificationMetrics notificationMetrics(MeterRegistry registry) {
    return new MicrometerNotificationMetrics(registry);
  }

  @Bean
  ChannelProvider channelProvider() {
    return new FakeChannelProvider();
  }

  @Bean
  RetryPolicy retryPolicy(AppProperties properties) {
    return new RetryPolicy(
        properties.retry().maxAttempts(), properties.retry().baseDelay(), properties.retry().jitterBoundMs());
  }

  @Bean
  NotificationService notificationService(
      NotificationStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, NotificationMetrics metrics) {
    return new NotificationService(store, unitOfWork, clock, mapper, metrics);
  }

  @Bean
  DeliveryService deliveryService(
      NotificationStore store,
      UnitOfWork unitOfWork,
      ChannelProvider provider,
      Clock clock,
      RetryPolicy retryPolicy,
      ObjectMapper mapper,
      NotificationMetrics metrics,
      AppProperties properties) {
    return new DeliveryService(
        store, unitOfWork, provider, clock, retryPolicy, properties.providerTimeout(), mapper, metrics);
  }

  @Bean
  RetryScheduler retryScheduler(
      NotificationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      NotificationMetrics metrics,
      AppProperties properties) {
    return new RetryScheduler(store, unitOfWork, clock, mapper, metrics, properties.workers().batchSize());
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  RelayCrashSwitch relayCrashSwitch() {
    return new RelayCrashSwitch();
  }

  @Bean
  OutboxRelay outboxRelay(
      NotificationStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      NotificationMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Notification platform")
            .version("v1")
            .description("Local study API. Providers are fakes. Accepted is not delivered."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
