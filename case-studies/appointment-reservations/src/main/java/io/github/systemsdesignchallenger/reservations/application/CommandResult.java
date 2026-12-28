package io.github.systemsdesignchallenger.reservations.application;

public record CommandResult(int status, String body, boolean replay) {}
