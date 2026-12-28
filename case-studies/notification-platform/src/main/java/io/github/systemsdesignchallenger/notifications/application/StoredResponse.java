package io.github.systemsdesignchallenger.notifications.application;

public record StoredResponse(String requestHash, int status, String body) {}
