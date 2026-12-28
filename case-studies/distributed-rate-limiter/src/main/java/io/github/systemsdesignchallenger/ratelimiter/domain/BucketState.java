package io.github.systemsdesignchallenger.ratelimiter.domain;

public record BucketState(long tokensMilli, long timestampMicros) {}
