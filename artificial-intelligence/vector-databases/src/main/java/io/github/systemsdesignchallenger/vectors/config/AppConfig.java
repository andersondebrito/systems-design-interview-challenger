package io.github.systemsdesignchallenger.vectors.config;

import io.github.systemsdesignchallenger.vectors.adapters.out.metrics.MicrometerVectorMetrics;
import io.github.systemsdesignchallenger.vectors.adapters.out.postgres.JdbcDocumentStore;
import io.github.systemsdesignchallenger.vectors.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.vectors.application.DocumentService;
import io.github.systemsdesignchallenger.vectors.application.EmbeddingProvider;
import io.github.systemsdesignchallenger.vectors.application.LocalFixtureEmbeddingProvider;
import io.github.systemsdesignchallenger.vectors.application.VectorMetrics;
import io.github.systemsdesignchallenger.vectors.application.port.DocumentStore;
import io.github.systemsdesignchallenger.vectors.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.vectors.domain.VectorException;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
  DocumentStore documentStore(JdbcClient jdbcClient) {
    return new JdbcDocumentStore(jdbcClient);
  }

  @Bean
  VectorMetrics vectorMetrics(MeterRegistry registry) {
    return new MicrometerVectorMetrics(registry);
  }

  @Bean
  EmbeddingProvider embeddingProvider(AppProperties properties) {
    if (!LocalFixtureEmbeddingProvider.MODEL.equals(properties.embedding().model())
        || !LocalFixtureEmbeddingProvider.VERSION.equals(properties.embedding().version())
        || properties.embedding().dimension() != LocalFixtureEmbeddingProvider.DIMENSION) {
      throw new VectorException(
          VectorException.Kind.UNAVAILABLE, "Only the local-fixture embedding provider is configured");
    }
    return new LocalFixtureEmbeddingProvider();
  }

  @Bean
  DocumentService documentService(
      DocumentStore store,
      UnitOfWork unitOfWork,
      EmbeddingProvider embeddings,
      Clock clock,
      VectorMetrics metrics,
      AppProperties properties) {
    return new DocumentService(store, unitOfWork, embeddings, clock, metrics, properties);
  }

  @Bean
  ApplicationRunner requirePgvector(DocumentStore store) {
    return args -> store.requireVectorExtension();
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Vector databases")
            .version("v1")
            .description(
                "Local study API. Embeddings use a deterministic local fixture, not a semantic-quality model."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
