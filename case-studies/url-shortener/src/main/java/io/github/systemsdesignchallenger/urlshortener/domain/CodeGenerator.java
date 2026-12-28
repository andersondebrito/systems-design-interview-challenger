package io.github.systemsdesignchallenger.urlshortener.domain;

@FunctionalInterface
public interface CodeGenerator {
  String next();
}
