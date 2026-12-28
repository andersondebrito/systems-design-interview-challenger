package io.github.systemsdesignchallenger.ratelimiter.config;

import io.github.systemsdesignchallenger.ratelimiter.adapters.out.metrics.MicrometerLimiterMetrics;
import io.github.systemsdesignchallenger.ratelimiter.adapters.out.redis.RedisAdmissionStore;
import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionService;
import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionStore;
import io.github.systemsdesignchallenger.ratelimiter.application.LimiterMetrics;
import io.github.systemsdesignchallenger.ratelimiter.application.PolicyCatalog;
import io.github.systemsdesignchallenger.ratelimiter.domain.Policy;
import io.micrometer.core.instrument.MeterRegistry;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;

@Configuration
public class AppConfig {
  @Bean
  PolicyCatalog policyCatalog(AppProperties properties) {
    Map<String, Policy> policies = new LinkedHashMap<>();
    properties.policies().forEach((name, props) -> policies.put(
        name,
        new Policy(
            name,
            props.capacity(),
            props.refillMilliPerSecond(),
            props.maxCost(),
            props.ttlSeconds(),
            props.failMode())));
    return new PolicyCatalog(policies);
  }

  @Bean
  DefaultRedisScript<List> tokenBucketScript() {
    DefaultRedisScript<List> script = new DefaultRedisScript<>();
    script.setScriptSource(new ResourceScriptSource(new ClassPathResource("redis/token-bucket.lua")));
    script.setResultType(List.class);
    return script;
  }

  @Bean
  AdmissionStore admissionStore(StringRedisTemplate redis, DefaultRedisScript<List> script) {
    return new RedisAdmissionStore(redis, script);
  }

  @Bean
  LimiterMetrics limiterMetrics(MeterRegistry registry) {
    return new MicrometerLimiterMetrics(registry);
  }

  @Bean
  AdmissionService admissionService(PolicyCatalog policies, AdmissionStore store, LimiterMetrics metrics) {
    return new AdmissionService(policies, store, metrics);
  }

  @Bean
  OpenAPI openAPI() {
    return new OpenAPI()
        .info(new Info()
            .title("Distributed rate limiter")
            .version("v1")
            .description("Local study limiter. One Redis key per principal and policy."))
        .components(new Components().addSecuritySchemes(
            "basic", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
  }
}
