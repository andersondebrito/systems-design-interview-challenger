package io.github.systemsdesignchallenger.checkout.config;

import io.github.systemsdesignchallenger.checkout.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.checkout.adapters.out.metrics.MicrometerCheckoutMetrics;
import io.github.systemsdesignchallenger.checkout.adapters.out.payment.FakePaymentProvider;
import io.github.systemsdesignchallenger.checkout.adapters.out.postgres.JdbcCheckoutStore;
import io.github.systemsdesignchallenger.checkout.adapters.out.postgres.JdbcInventoryAdapter;
import io.github.systemsdesignchallenger.checkout.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.checkout.application.CheckoutMetrics;
import io.github.systemsdesignchallenger.checkout.application.CheckoutService;
import io.github.systemsdesignchallenger.checkout.application.CheckoutStore;
import io.github.systemsdesignchallenger.checkout.application.EventPublisher;
import io.github.systemsdesignchallenger.checkout.application.InventoryPort;
import io.github.systemsdesignchallenger.checkout.application.OutboxRelay;
import io.github.systemsdesignchallenger.checkout.application.PaymentPort;
import io.github.systemsdesignchallenger.checkout.application.PaymentSwitch;
import io.github.systemsdesignchallenger.checkout.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.checkout.application.RollbackSwitch;
import io.github.systemsdesignchallenger.checkout.application.SagaOrchestrator;
import io.github.systemsdesignchallenger.checkout.application.UnitOfWork;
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
  CheckoutStore checkoutStore(JdbcClient jdbcClient) {
    return new JdbcCheckoutStore(jdbcClient);
  }

  @Bean
  InventoryPort inventoryPort(JdbcClient jdbcClient, UnitOfWork unitOfWork, Clock clock) {
    return new JdbcInventoryAdapter(jdbcClient, unitOfWork, clock);
  }

  @Bean
  PaymentSwitch paymentSwitch() {
    return new PaymentSwitch();
  }

  @Bean
  PaymentPort paymentPort(
      JdbcClient jdbcClient, UnitOfWork unitOfWork, Clock clock, PaymentSwitch paymentSwitch) {
    return new FakePaymentProvider(jdbcClient, unitOfWork, clock, paymentSwitch);
  }

  @Bean
  CheckoutMetrics checkoutMetrics(MeterRegistry registry) {
    return new MicrometerCheckoutMetrics(registry);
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
  SagaOrchestrator sagaOrchestrator(
      CheckoutStore store,
      InventoryPort inventory,
      PaymentPort payment,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      CheckoutMetrics metrics,
      AppProperties properties) {
    return new SagaOrchestrator(
        store, inventory, payment, unitOfWork, clock, mapper, metrics, properties.paymentTimeout());
  }

  @Bean
  CheckoutService checkoutService(
      CheckoutStore store,
      InventoryPort inventory,
      PaymentPort payment,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      CheckoutMetrics metrics,
      RollbackSwitch rollbackSwitch,
      SagaOrchestrator saga) {
    return new CheckoutService(
        store, inventory, payment, unitOfWork, clock, mapper, metrics, rollbackSwitch, saga);
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      CheckoutStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      CheckoutMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("E-commerce checkout")
            .version("v1")
            .description("Local study API. Catalog prices and payments are synthetic."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
