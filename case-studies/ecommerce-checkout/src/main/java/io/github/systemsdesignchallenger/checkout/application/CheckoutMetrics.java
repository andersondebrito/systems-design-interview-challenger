package io.github.systemsdesignchallenger.checkout.application;

public interface CheckoutMetrics {
  void record(String action, String outcome);
}
