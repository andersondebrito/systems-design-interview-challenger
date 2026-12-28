package io.github.systemsdesignchallenger.urlshortener.config;

import io.github.systemsdesignchallenger.urlshortener.adapters.out.metrics.MicrometerShortenerMetrics;
import io.github.systemsdesignchallenger.urlshortener.adapters.out.postgres.JdbcLinkStore;
import io.github.systemsdesignchallenger.urlshortener.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.urlshortener.adapters.out.ratelimit.InMemoryCreationRateLimiter;
import io.github.systemsdesignchallenger.urlshortener.adapters.out.redis.RedisRedirectCache;
import io.github.systemsdesignchallenger.urlshortener.application.CreationRateLimiter;
import io.github.systemsdesignchallenger.urlshortener.application.LinkService;
import io.github.systemsdesignchallenger.urlshortener.application.LinkStore;
import io.github.systemsdesignchallenger.urlshortener.application.RedirectCache;
import io.github.systemsdesignchallenger.urlshortener.application.ShortenerMetrics;
import io.github.systemsdesignchallenger.urlshortener.application.UnitOfWork;
import io.github.systemsdesignchallenger.urlshortener.domain.CodeGenerator;
import io.github.systemsdesignchallenger.urlshortener.domain.SecureRandomBase62CodeGenerator;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
  LinkStore linkStore(JdbcClient jdbcClient) {
    return new JdbcLinkStore(jdbcClient);
  }

  @Bean
  RedirectCache redirectCache(StringRedisTemplate redis) {
    return new RedisRedirectCache(redis);
  }

  @Bean
  CodeGenerator codeGenerator(AppProperties properties) {
    return new SecureRandomBase62CodeGenerator(properties.codeLength());
  }

  @Bean
  CreationRateLimiter creationRateLimiter(AppProperties properties) {
    AppProperties.RateLimit limit = properties.rateLimit();
    return new InMemoryCreationRateLimiter(limit.capacity(), limit.refillPerSecond(), limit.maxOwners());
  }

  @Bean
  ShortenerMetrics shortenerMetrics(MeterRegistry registry) {
    return new MicrometerShortenerMetrics(registry);
  }

  @Bean
  LinkService linkService(
      LinkStore store,
      RedirectCache cache,
      CodeGenerator generator,
      CreationRateLimiter rateLimiter,
      UnitOfWork unitOfWork,
      Clock clock,
      ShortenerMetrics metrics,
      AppProperties properties) {
    return new LinkService(
        store,
        cache,
        generator,
        rateLimiter,
        unitOfWork,
        clock,
        metrics,
        properties.codeRetries(),
        properties.publicBaseUrl(),
        properties.cacheMaxTtl(),
        properties.negativeCacheTtl());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info().title("URL shortener").version("v1").description(
            "Local study API. Destinations are synthetic. This service is an authenticated open redirector."))
        .components(new Components().addSecuritySchemes(
            "basic",
            new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
