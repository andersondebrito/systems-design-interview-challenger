package io.github.systemsdesignchallenger.urlshortener.domain;

import java.security.SecureRandom;

public final class SecureRandomBase62CodeGenerator implements CodeGenerator {
  static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

  private final SecureRandom random;
  private final int length;

  public SecureRandomBase62CodeGenerator(int length) {
    this(new SecureRandom(), length);
  }

  SecureRandomBase62CodeGenerator(SecureRandom random, int length) {
    if (length < 6 || length > 16) {
      throw new IllegalArgumentException("Code length must be between 6 and 16");
    }
    this.random = random;
    this.length = length;
  }

  @Override
  public String next() {
    char[] chars = new char[length];
    for (int i = 0; i < length; i++) {
      chars[i] = ALPHABET.charAt(random.nextInt(ALPHABET.length()));
    }
    return new String(chars);
  }
}
