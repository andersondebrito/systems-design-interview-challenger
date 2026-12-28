package io.github.systemsdesignchallenger.urlshortener.application;

import java.util.List;

public record LinkPage(List<LinkView> items, String nextCursor) {}
