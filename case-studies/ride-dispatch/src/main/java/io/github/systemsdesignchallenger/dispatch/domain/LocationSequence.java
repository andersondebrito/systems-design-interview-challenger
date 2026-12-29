package io.github.systemsdesignchallenger.dispatch.domain;

public record LocationSequence(long value) {
  public LocationSequence {
    if (value < 1) {
      throw new DispatchException(DispatchException.Kind.INVALID_REQUEST, "Location sequence is invalid");
    }
  }
}
