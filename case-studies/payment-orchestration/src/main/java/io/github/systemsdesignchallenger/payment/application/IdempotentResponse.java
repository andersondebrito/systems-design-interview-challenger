package io.github.systemsdesignchallenger.payment.application;

public record IdempotentResponse(int status, String body) {}
