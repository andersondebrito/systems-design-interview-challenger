package io.github.systemsdesignchallenger.reservations.application;

public record StoredResponse(String requestHash, int status, String body) {}
