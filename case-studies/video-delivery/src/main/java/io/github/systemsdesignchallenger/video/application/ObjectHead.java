package io.github.systemsdesignchallenger.video.application;

public record ObjectHead(String key, long sizeBytes, String contentType, byte[] prefix) {}
