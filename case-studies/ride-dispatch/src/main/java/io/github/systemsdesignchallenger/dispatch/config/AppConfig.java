package io.github.systemsdesignchallenger.dispatch.config;

import io.github.systemsdesignchallenger.dispatch.adapters.out.metrics.MicrometerDispatchMetrics;
import io.github.systemsdesignchallenger.dispatch.adapters.out.postgres.JdbcDispatchStore;
import io.github.systemsdesignchallenger.dispatch.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.dispatch.adapters.out.redis.RedisGeoIndex;
import io.github.systemsdesignchallenger.dispatch.application.DispatchMetrics;
import io.github.systemsdesignchallenger.dispatch.application.DispatchService;
import io.github.systemsdesignchallenger.dispatch.application.GeoIndex;
import io.github.systemsdesignchallenger.dispatch.application.SearchBulkhead;
import io.github.systemsdesignchallenger.dispatch.application.port.DispatchStore;
import io.github.systemsdesignchallenger.dispatch.application.port.UnitOfWork;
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
  DispatchStore dispatchStore(JdbcClient jdbcClient) {
    return new JdbcDispatchStore(jdbcClient);
  }

  @Bean
  GeoIndex geoIndex(StringRedisTemplate redis) {
    return new RedisGeoIndex(redis);
  }

  @Bean
  DispatchMetrics dispatchMetrics(MeterRegistry registry) {
    return new MicrometerDispatchMetrics(registry);
  }

  @Bean
  SearchBulkhead searchBulkhead(AppProperties properties) {
    return new SearchBulkhead(properties.searchBulkhead());
  }

  @Bean
  DispatchService dispatchService(
      DispatchStore store,
      GeoIndex geoIndex,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      DispatchMetrics metrics,
      SearchBulkhead bulkhead,
      AppProperties properties) {
    return new DispatchService(
        store,
        geoIndex,
        unitOfWork,
        clock,
        mapper,
        metrics,
        bulkhead,
        properties.radiusMeters(),
        properties.locationTtl(),
        properties.offerTtl(),
        properties.requestTtl(),
        properties.searchLimit(),
        properties.sqlFallbackLimit());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Ride dispatch")
            .version("v1")
            .description("Local study API. Coordinates and rides are synthetic."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
