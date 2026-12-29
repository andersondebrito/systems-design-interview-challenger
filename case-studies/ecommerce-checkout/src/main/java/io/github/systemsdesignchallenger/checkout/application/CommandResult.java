package io.github.systemsdesignchallenger.checkout.application;

public record CommandResult(int status, String body, boolean replay) {}
