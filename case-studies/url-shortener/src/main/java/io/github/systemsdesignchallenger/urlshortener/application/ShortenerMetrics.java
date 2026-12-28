package io.github.systemsdesignchallenger.urlshortener.application;

public interface ShortenerMetrics {
  void created(String result);

  void redirected(String source);

  void cacheFallback();
}
