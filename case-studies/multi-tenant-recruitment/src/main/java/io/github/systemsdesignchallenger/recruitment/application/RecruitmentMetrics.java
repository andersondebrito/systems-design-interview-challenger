package io.github.systemsdesignchallenger.recruitment.application;

public interface RecruitmentMetrics {
  void record(String action, String outcome);
}
