package io.github.systemsdesignchallenger.video.config;

import io.github.systemsdesignchallenger.video.adapters.out.metrics.MicrometerVideoMetrics;
import io.github.systemsdesignchallenger.video.adapters.out.postgres.JdbcAssetStore;
import io.github.systemsdesignchallenger.video.adapters.out.postgres.JdbcUnitOfWork;
import io.github.systemsdesignchallenger.video.adapters.out.s3.S3ObjectStore;
import io.github.systemsdesignchallenger.video.application.AssetService;
import io.github.systemsdesignchallenger.video.application.AssetStore;
import io.github.systemsdesignchallenger.video.application.ObjectStore;
import io.github.systemsdesignchallenger.video.application.OutboxRelay;
import io.github.systemsdesignchallenger.video.application.TranscodeService;
import io.github.systemsdesignchallenger.video.application.TranscodeSwitch;
import io.github.systemsdesignchallenger.video.application.UnitOfWork;
import io.github.systemsdesignchallenger.video.application.VideoMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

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
  AssetStore assetStore(JdbcClient jdbcClient) {
    return new JdbcAssetStore(jdbcClient);
  }

  @Bean
  VideoMetrics videoMetrics(MeterRegistry registry) {
    return new MicrometerVideoMetrics(registry);
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean(S3Client.class)
  S3Client s3Client(AppProperties properties) {
    return S3Client.builder()
        .endpointOverride(URI.create(properties.s3().endpoint()))
        .region(Region.of(properties.s3().region()))
        .credentialsProvider(credentials(properties))
        .forcePathStyle(true)
        .httpClient(UrlConnectionHttpClient.builder()
            .connectionTimeout(Duration.ofSeconds(1))
            .socketTimeout(Duration.ofSeconds(2))
            .build())
        .build();
  }

  @Bean(destroyMethod = "close")
  @ConditionalOnMissingBean(S3Presigner.class)
  S3Presigner s3Presigner(AppProperties properties) {
    return S3Presigner.builder()
        .endpointOverride(URI.create(properties.s3().endpoint()))
        .region(Region.of(properties.s3().region()))
        .credentialsProvider(credentials(properties))
        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
        .build();
  }

  @Bean
  ObjectStore objectStore(S3Client client, S3Presigner presigner, AppProperties properties, Clock clock) {
    return new S3ObjectStore(client, presigner, properties.s3().bucket(), clock);
  }

  @Bean
  AssetService assetService(
      AssetStore store, ObjectStore objects, UnitOfWork unitOfWork, Clock clock, VideoMetrics metrics, AppProperties properties) {
    return new AssetService(
        store,
        objects,
        unitOfWork,
        clock,
        metrics,
        properties.upload().maxBytes(),
        properties.upload().sessionTtl(),
        properties.upload().putTtl(),
        properties.playback().ttl());
  }

  @Bean
  TranscodeService transcodeService(
      AssetStore store,
      ObjectStore objects,
      UnitOfWork unitOfWork,
      Clock clock,
      VideoMetrics metrics,
      TranscodeSwitch transcodeSwitch,
      AppProperties properties) {
    return new TranscodeService(
        store, objects, unitOfWork, clock, metrics, transcodeSwitch, properties.retry().maxAttempts());
  }

  @Bean
  OutboxRelay outboxRelay(
      AssetStore store,
      TranscodeService transcoder,
      UnitOfWork unitOfWork,
      Clock clock,
      VideoMetrics metrics,
      AppProperties properties) {
    return new OutboxRelay(
        store, transcoder, unitOfWork, clock, metrics, properties.workers().batchSize(), properties.retry().maxAttempts());
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Video delivery")
            .version("v1")
            .description("Local study API. Metadata lives in PostgreSQL. Bytes live in a private S3-compatible store."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }

  private static StaticCredentialsProvider credentials(AppProperties properties) {
    return StaticCredentialsProvider.create(
        AwsBasicCredentials.create(properties.s3().accessKey(), properties.s3().secretKey()));
  }
}
