package io.github.systemsdesignchallenger.recruitment.domain;

import java.util.regex.Pattern;

public record ActorId(String value) {
  private static final Pattern PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,31}$");

  public ActorId {
    if (value == null || !PATTERN.matcher(value).matches()) {
      throw new RecruitmentException(RecruitmentException.Kind.INVALID_REQUEST, "Actor id is invalid");
    }
  }

  public static ActorId parse(String value) {
    return new ActorId(value);
  }
}
