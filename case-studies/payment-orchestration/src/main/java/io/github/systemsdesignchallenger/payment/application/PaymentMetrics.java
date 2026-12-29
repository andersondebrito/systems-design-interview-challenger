package io.github.systemsdesignchallenger.payment.application;

public interface PaymentMetrics {
  void record(String action, String outcome);
}
