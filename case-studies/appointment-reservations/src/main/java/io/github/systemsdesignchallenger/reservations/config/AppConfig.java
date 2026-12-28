package io.github.systemsdesignchallenger.reservations.config;

import io.github.systemsdesignchallenger.reservations.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.reservations.adapters.out.metrics.MicrometerReservationMetrics;
import io.github.systemsdesignchallenger.reservations.adapters.out.postgres.JdbcReservationStore;
import io.github.systemsdesignchallenger.reservations.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.reservations.application.EventPublisher;
import io.github.systemsdesignchallenger.reservations.application.OutboxRelay;
import io.github.systemsdesignchallenger.reservations.application.ProjectionService;
import io.github.systemsdesignchallenger.reservations.application.RelayCrashSwitch;
import io.github.systemsdesignchallenger.reservations.application.ReservationMetrics;
import io.github.systemsdesignchallenger.reservations.application.ReservationService;
import io.github.systemsdesignchallenger.reservations.application.ReservationStore;
import io.github.systemsdesignchallenger.reservations.application.UnitOfWork;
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
  ReservationStore reservationStore(JdbcClient jdbcClient) {
    return new JdbcReservationStore(jdbcClient);
  }

  @Bean
  ReservationMetrics reservationMetrics(MeterRegistry registry) {
    return new MicrometerReservationMetrics(registry);
  }

  @Bean
  ReservationService reservationService(
      ReservationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      ReservationMetrics metrics,
      AppProperties properties) {
    return new ReservationService(store, unitOfWork, clock, properties.holdTtl(), mapper, metrics);
  }

  @Bean
  ProjectionService projectionService(
      ReservationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      ReservationMetrics metrics) {
    return new ProjectionService(store, unitOfWork, clock, mapper, metrics);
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
      ReservationStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      RelayCrashSwitch crashSwitch,
      ReservationMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, crashSwitch, metrics, properties.workers().batchSize());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Appointment reservations")
            .version("v1")
            .description("Local study API. Slots are synthetic. Holds expire."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
