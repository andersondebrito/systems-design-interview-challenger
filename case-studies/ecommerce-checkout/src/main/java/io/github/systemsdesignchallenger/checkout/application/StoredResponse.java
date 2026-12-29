package io.github.systemsdesignchallenger.checkout.application;

public record StoredResponse(String requestHash, int status, String body) {}
