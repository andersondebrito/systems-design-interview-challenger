package io.github.systemsdesignchallenger.urlshortener.adapters.out.metrics;

import io.github.systemsdesignchallenger.urlshortener.application.ShortenerMetrics;
import io.micrometer.core.instrument.MeterRegistry;

public final class MicrometerShortenerMetrics implements ShortenerMetrics {
  private final MeterRegistry registry;

  public MicrometerShortenerMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void created(String result) {
    registry.counter("url_shortener_creates", "result", result).increment();
  }

  @Override
  public void redirected(String source) {
    registry.counter("url_shortener_redirects", "source", source).increment();
  }

  @Override
  public void cacheFallback() {
    registry.counter("url_shortener_cache_fallback").increment();
  }
}
