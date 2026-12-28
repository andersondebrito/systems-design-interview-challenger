package io.github.systemsdesignchallenger.notifications.application;

public record CommandResult(int status, String body, boolean replay) {}
