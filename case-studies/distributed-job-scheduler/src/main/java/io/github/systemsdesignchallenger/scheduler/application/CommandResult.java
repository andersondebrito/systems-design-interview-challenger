package io.github.systemsdesignchallenger.scheduler.application;

public record CommandResult(int status, String body, boolean replay) {}
