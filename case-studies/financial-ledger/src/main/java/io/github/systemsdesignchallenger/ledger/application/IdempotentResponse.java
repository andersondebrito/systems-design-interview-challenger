package io.github.systemsdesignchallenger.ledger.application;

public record IdempotentResponse(int status, String body) {}
