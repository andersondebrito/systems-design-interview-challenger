package io.github.systemsdesignchallenger.scheduler.application;

public record StoredResponse(String requestHash, int status, String body) {}
