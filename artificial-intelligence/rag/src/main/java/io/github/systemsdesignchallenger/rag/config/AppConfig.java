package io.github.systemsdesignchallenger.rag.config;

import io.github.systemsdesignchallenger.rag.adapters.out.metrics.MicrometerRagMetrics;
import io.github.systemsdesignchallenger.rag.adapters.out.postgres.JdbcKnowledgeStore;
import io.github.systemsdesignchallenger.rag.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.rag.application.AnswerProvider;
import io.github.systemsdesignchallenger.rag.application.AskService;
import io.github.systemsdesignchallenger.rag.application.DisabledRealAnswerProvider;
import io.github.systemsdesignchallenger.rag.application.EmbeddingProvider;
import io.github.systemsdesignchallenger.rag.application.ExtractiveStubAnswerProvider;
import io.github.systemsdesignchallenger.rag.application.LocalFixtureEmbeddingProvider;
import io.github.systemsdesignchallenger.rag.application.RagMetrics;
import io.github.systemsdesignchallenger.rag.application.TimeoutFixtureAnswerProvider;
import io.github.systemsdesignchallenger.rag.application.port.KnowledgeStore;
import io.github.systemsdesignchallenger.rag.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.rag.domain.RagException;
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
  KnowledgeStore knowledgeStore(JdbcClient jdbcClient) {
    return new JdbcKnowledgeStore(jdbcClient);
  }

  @Bean
  RagMetrics ragMetrics(MeterRegistry registry) {
    return new MicrometerRagMetrics(registry);
  }

  @Bean
  EmbeddingProvider embeddingProvider(AppProperties properties) {
    if (!LocalFixtureEmbeddingProvider.MODEL.equals(properties.embedding().model())
        || !LocalFixtureEmbeddingProvider.VERSION.equals(properties.embedding().version())
        || properties.embedding().dimension() != LocalFixtureEmbeddingProvider.DIMENSION) {
      throw new RagException(
          RagException.Kind.UNAVAILABLE, "Only the local-fixture embedding provider is configured");
    }
    return new LocalFixtureEmbeddingProvider();
  }

  @Bean
  AnswerProvider answerProvider(AppProperties properties) {
    String mode = properties.provider().mode();
    if ("timeout-fixture".equals(mode)) {
      return new TimeoutFixtureAnswerProvider();
    }
    if ("real".equals(mode)) {
      return new DisabledRealAnswerProvider(
          properties.provider().real().enabled(), properties.provider().real().consent());
    }
    if (!"extractive-stub".equals(mode)) {
      throw new RagException(RagException.Kind.UNAVAILABLE, "Unknown answer provider mode");
    }
    return new ExtractiveStubAnswerProvider();
  }

  @Bean
  AskService askService(
      KnowledgeStore store,
      UnitOfWork unitOfWork,
      EmbeddingProvider embeddings,
      AnswerProvider answers,
      Clock clock,
      RagMetrics metrics,
      AppProperties properties) {
    return new AskService(store, unitOfWork, embeddings, answers, clock, metrics, properties);
  }

  @Bean
  ApplicationRunner requirePgvector(KnowledgeStore store) {
    return args -> store.requireVectorExtension();
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("RAG")
            .version("v1")
            .description(
                "Local study API. Embeddings and answers use deterministic fakes, not a semantic model or LLM."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
