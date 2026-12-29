package io.github.systemsdesignchallenger.recruitment.application;

public record IdempotentResponse(int status, String body) {}
