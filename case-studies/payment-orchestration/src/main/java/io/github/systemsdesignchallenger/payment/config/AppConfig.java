package io.github.systemsdesignchallenger.payment.config;

import io.github.systemsdesignchallenger.payment.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.payment.adapters.out.metrics.MicrometerPaymentMetrics;
import io.github.systemsdesignchallenger.payment.adapters.out.postgres.JdbcPaymentStore;
import io.github.systemsdesignchallenger.payment.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.payment.adapters.out.provider.FakePaymentProvider;
import io.github.systemsdesignchallenger.payment.application.OutboxRelay;
import io.github.systemsdesignchallenger.payment.application.PaymentMetrics;
import io.github.systemsdesignchallenger.payment.application.PaymentService;
import io.github.systemsdesignchallenger.payment.application.ProviderSwitch;
import io.github.systemsdesignchallenger.payment.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.payment.application.RollbackSwitch;
import io.github.systemsdesignchallenger.payment.application.port.EventPublisher;
import io.github.systemsdesignchallenger.payment.application.port.PaymentProvider;
import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.application.port.UnitOfWork;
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
  PaymentStore paymentStore(JdbcClient jdbcClient) {
    return new JdbcPaymentStore(jdbcClient);
  }

  @Bean
  ProviderSwitch providerSwitch() {
    return new ProviderSwitch();
  }

  @Bean
  PaymentProvider paymentProvider(
      JdbcClient jdbcClient, UnitOfWork unitOfWork, Clock clock, ProviderSwitch providerSwitch) {
    return new FakePaymentProvider(jdbcClient, unitOfWork, clock, providerSwitch);
  }

  @Bean
  PaymentMetrics paymentMetrics(MeterRegistry registry) {
    return new MicrometerPaymentMetrics(registry);
  }

  @Bean
  RollbackSwitch rollbackSwitch() {
    return new RollbackSwitch();
  }

  @Bean
  RelayCrashSwitch relayCrashSwitch() {
    return new RelayCrashSwitch();
  }

  @Bean
  PaymentService paymentService(
      PaymentStore store,
      PaymentProvider provider,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      PaymentMetrics metrics,
      RollbackSwitch rollbackSwitch,
      AppProperties properties) {
    return new PaymentService(
        store,
        provider,
        unitOfWork,
        clock,
        mapper,
        metrics,
        rollbackSwitch,
        properties.webhookSecret(),
        properties.webhookTolerance(),
        properties.reconcileBudget());
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      PaymentStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      PaymentMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Payment orchestration")
            .version("v1")
            .description("Local study API. Amounts and provider outcomes are synthetic. No card data."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
