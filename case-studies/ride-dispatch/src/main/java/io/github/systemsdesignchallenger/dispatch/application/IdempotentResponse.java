package io.github.systemsdesignchallenger.dispatch.application;

public record IdempotentResponse(int status, String body) {}
