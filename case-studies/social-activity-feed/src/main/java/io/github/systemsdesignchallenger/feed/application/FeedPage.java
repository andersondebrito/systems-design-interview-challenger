package io.github.systemsdesignchallenger.feed.application;

import java.util.List;

public record FeedPage(List<PostView> posts, String nextCursor, long version, boolean cacheHit) {}
