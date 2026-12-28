package io.github.systemsdesignchallenger.urlshortener.application;

public sealed interface RedirectDecision {
  record Found(String destination, String source) implements RedirectDecision {}

  record Missing() implements RedirectDecision {}

  record Gone() implements RedirectDecision {}
}
