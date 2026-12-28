package io.github.systemsdesignchallenger.messaging.application;

import java.util.List;

public record HistoryPage(List<MessageView> messages, String nextBefore) {}
