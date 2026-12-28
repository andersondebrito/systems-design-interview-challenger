package io.github.systemsdesignchallenger.search.config;

import io.github.systemsdesignchallenger.search.adapters.out.kafka.KafkaEventPublisher;
import io.github.systemsdesignchallenger.search.adapters.out.metrics.MicrometerSearchMetrics;
import io.github.systemsdesignchallenger.search.adapters.out.opensearch.OpenSearchProductIndex;
import io.github.systemsdesignchallenger.search.adapters.out.postgres.JdbcCatalogStore;
import io.github.systemsdesignchallenger.search.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.search.application.CatalogService;
import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.application.EventPublisher;
import io.github.systemsdesignchallenger.search.application.IndexerService;
import io.github.systemsdesignchallenger.search.application.OutboxRelay;
import io.github.systemsdesignchallenger.search.application.ProductIndex;
import io.github.systemsdesignchallenger.search.application.ReindexService;
import io.github.systemsdesignchallenger.search.application.SearchMetrics;
import io.github.systemsdesignchallenger.search.application.SearchService;
import io.github.systemsdesignchallenger.search.application.UnitOfWork;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.time.Clock;
import javax.sql.DataSource;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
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
  CatalogStore catalogStore(JdbcClient jdbcClient) {
    return new JdbcCatalogStore(jdbcClient);
  }

  @Bean
  SearchMetrics searchMetrics(MeterRegistry registry) {
    return new MicrometerSearchMetrics(registry);
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean(OpenSearchTransport.class)
  OpenSearchTransport openSearchTransport(AppProperties properties) {
    HttpHost host = new HttpHost(
        properties.opensearch().scheme(), properties.opensearch().host(), properties.opensearch().port());
    return ApacheHttpClient5TransportBuilder.builder(host)
        .setRequestConfigCallback(builder -> builder
            .setConnectTimeout(Timeout.ofSeconds(1))
            .setResponseTimeout(Timeout.ofSeconds(10)))
        .build();
  }

  @Bean
  @ConditionalOnMissingBean(OpenSearchClient.class)
  OpenSearchClient openSearchClient(OpenSearchTransport transport) {
    return new OpenSearchClient(transport);
  }

  @Bean
  ProductIndex productIndex(OpenSearchClient client, AppProperties properties) {
    return new OpenSearchProductIndex(client, properties.opensearch().alias(), properties.search().pitKeepAlive());
  }

  @Bean
  CatalogService catalogService(
      CatalogStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, SearchMetrics metrics) {
    return new CatalogService(store, unitOfWork, clock, mapper, metrics);
  }

  @Bean
  SearchService searchService(
      CatalogStore store, CatalogService catalog, ProductIndex index, SearchMetrics metrics) {
    return new SearchService(store, catalog, index, metrics);
  }

  @Bean
  EventPublisher eventPublisher(KafkaTemplate<String, String> kafka, AppProperties properties) {
    return new KafkaEventPublisher(kafka, properties.kafka().topic());
  }

  @Bean
  OutboxRelay outboxRelay(
      CatalogStore store,
      UnitOfWork unitOfWork,
      EventPublisher publisher,
      Clock clock,
      SearchMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(store, unitOfWork, publisher, clock, metrics, properties.workers().batchSize());
  }

  @Bean
  IndexerService indexerService(
      CatalogStore store,
      UnitOfWork unitOfWork,
      ProductIndex index,
      Clock clock,
      ObjectMapper mapper,
      SearchMetrics metrics,
      AppProperties properties) {
    return new IndexerService(store, unitOfWork, index, clock, mapper, metrics, properties.search().maxAttempts());
  }

  @Bean
  ReindexService reindexService(
      CatalogStore store,
      UnitOfWork unitOfWork,
      ProductIndex index,
      IndexerService indexer,
      OutboxRelay relay,
      Clock clock,
      SearchMetrics metrics,
      AppProperties properties) {
    return new ReindexService(
        store, unitOfWork, index, indexer, relay, clock, metrics, properties.opensearch().alias());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Product search")
            .version("v1")
            .description("Local study API. PostgreSQL is the source of truth. Search is a derived projection."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
