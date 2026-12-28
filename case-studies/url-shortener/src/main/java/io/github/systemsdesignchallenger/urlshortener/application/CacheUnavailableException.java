package io.github.systemsdesignchallenger.urlshortener.application;

public final class CacheUnavailableException extends RuntimeException {
  public CacheUnavailableException(Throwable cause) {
    super("Redirect cache is unavailable", cause);
  }
}
