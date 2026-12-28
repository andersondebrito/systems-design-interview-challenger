package io.github.systemsdesignchallenger.feed.config;

import io.github.systemsdesignchallenger.feed.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.feed.adapters.out.metrics.MicrometerFeedMetrics;
import io.github.systemsdesignchallenger.feed.adapters.out.postgres.JdbcFeedStore;
import io.github.systemsdesignchallenger.feed.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.feed.adapters.out.redis.RedisFeedCache;
import io.github.systemsdesignchallenger.feed.application.EventPublisher;
import io.github.systemsdesignchallenger.feed.application.FanoutCrashSwitch;
import io.github.systemsdesignchallenger.feed.application.FanoutService;
import io.github.systemsdesignchallenger.feed.application.FeedCache;
import io.github.systemsdesignchallenger.feed.application.FeedMetrics;
import io.github.systemsdesignchallenger.feed.application.FeedService;
import io.github.systemsdesignchallenger.feed.application.FeedStore;
import io.github.systemsdesignchallenger.feed.application.OutboxRelay;
import io.github.systemsdesignchallenger.feed.application.UnitOfWork;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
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
  FeedStore feedStore(JdbcClient jdbcClient) {
    return new JdbcFeedStore(jdbcClient);
  }

  @Bean
  FeedMetrics feedMetrics(MeterRegistry registry) {
    return new MicrometerFeedMetrics(registry);
  }

  @Bean
  FeedCache feedCache(StringRedisTemplate redis, AppProperties properties) {
    return new RedisFeedCache(
        redis, Duration.ofSeconds(properties.cache().ttlSeconds()), properties.cache().maxPageSize());
  }

  @Bean
  FanoutCrashSwitch fanoutCrashSwitch() {
    return new FanoutCrashSwitch();
  }

  @Bean
  FeedService feedService(
      FeedStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      FeedMetrics metrics,
      FeedCache cache,
      AppProperties properties) {
    return new FeedService(
        store, unitOfWork, clock, mapper, metrics, cache, properties.fanout().celebrityThreshold());
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      FeedStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      FeedMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, metrics, properties.workers().batchSize());
  }

  @Bean
  FanoutService fanoutService(
      FeedStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      FeedMetrics metrics,
      FeedCache cache,
      FanoutCrashSwitch crashSwitch,
      AppProperties properties) {
    return new FanoutService(
        store, unitOfWork, clock, mapper, metrics, cache, crashSwitch, properties.fanout().batchSize());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Social activity feed")
            .version("v1")
            .description("Local study API. Chronological hybrid feed. No recommender."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
