package io.github.systemsdesignchallenger.notifications.application;

import java.util.Map;

public record BacklogView(Map<String, Integer> counts, int unpublishedOutbox, int deadLetters) {}
