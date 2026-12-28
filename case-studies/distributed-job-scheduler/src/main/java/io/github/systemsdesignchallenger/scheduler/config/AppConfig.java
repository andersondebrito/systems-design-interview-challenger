package io.github.systemsdesignchallenger.scheduler.config;

import io.github.systemsdesignchallenger.scheduler.adapters.out.handler.SyntheticReportHandler;
import io.github.systemsdesignchallenger.scheduler.adapters.out.metrics.MicrometerSchedulerMetrics;
import io.github.systemsdesignchallenger.scheduler.adapters.out.postgres.JdbcEffectSink;
import io.github.systemsdesignchallenger.scheduler.adapters.out.postgres.JdbcJobStore;
import io.github.systemsdesignchallenger.scheduler.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.scheduler.application.CrashSwitch;
import io.github.systemsdesignchallenger.scheduler.application.EffectSink;
import io.github.systemsdesignchallenger.scheduler.application.JobHandler;
import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.application.JobStore;
import io.github.systemsdesignchallenger.scheduler.application.SchedulerMetrics;
import io.github.systemsdesignchallenger.scheduler.application.UnitOfWork;
import io.github.systemsdesignchallenger.scheduler.application.WorkerService;
import io.github.systemsdesignchallenger.scheduler.domain.RetryPolicy;
import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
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
  JobStore jobStore(JdbcClient jdbcClient, ObjectMapper mapper) {
    return new JdbcJobStore(jdbcClient, mapper);
  }

  @Bean
  EffectSink effectSink(JdbcClient jdbcClient, UnitOfWork unitOfWork, JobStore store) {
    return new JdbcEffectSink(jdbcClient, unitOfWork, store);
  }

  @Bean
  SchedulerMetrics schedulerMetrics(MeterRegistry registry) {
    return new MicrometerSchedulerMetrics(registry);
  }

  @Bean
  CrashSwitch crashSwitch() {
    return new CrashSwitch();
  }

  @Bean
  JobHandler jobHandler(EffectSink sink, Clock clock) {
    return new SyntheticReportHandler(sink, clock);
  }

  @Bean
  RetryPolicy retryPolicy(AppProperties properties) {
    return new RetryPolicy(
        properties.retry().maxAttempts(), properties.retry().baseDelay(), properties.retry().jitterBoundMs());
  }

  @Bean
  JobService jobService(
      JobStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, SchedulerMetrics metrics) {
    return new JobService(store, unitOfWork, clock, mapper, metrics);
  }

  @Bean
  WorkerService workerService(
      JobStore store,
      UnitOfWork unitOfWork,
      JobHandler handler,
      Clock clock,
      RetryPolicy retryPolicy,
      SchedulerMetrics metrics,
      CrashSwitch crashSwitch,
      AppProperties properties) {
    return new WorkerService(
        store,
        unitOfWork,
        handler,
        clock,
        retryPolicy,
        properties.worker().leaseDuration(),
        properties.worker().batchSize(),
        WorkerId.parse(properties.worker().id()),
        properties.worker().poolLimit(),
        metrics,
        crashSwitch);
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Distributed job scheduler")
            .version("v1")
            .description("Local study API. Cluster exclusivity comes from PostgreSQL claims and fencing, not from an in-process schedule annotation."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
