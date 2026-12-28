package io.github.systemsdesignchallenger.scheduler.domain;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public record Payload(Map<String, String> values) {
  private static final Set<String> ALLOWED = Set.of("reportName", "failMode");

  public Payload {
    if (values == null) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Payload is required");
    }
    TreeMap<String, String> copy = new TreeMap<>();
    int total = 0;
    for (Map.Entry<String, String> entry : values.entrySet()) {
      String key = entry.getKey();
      String value = entry.getValue();
      if (key == null || value == null || !ALLOWED.contains(key) || key.length() > 32 || value.length() > 64) {
        throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Payload is invalid");
      }
      total += key.length() + value.length();
      copy.put(key, value);
    }
    if (copy.size() > 4 || total > 256) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "Payload is too large");
    }
    String reportName = copy.get("reportName");
    if (reportName == null || !reportName.matches("^[a-z0-9-]{1,32}$")) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "reportName is invalid");
    }
    String failMode = copy.getOrDefault("failMode", "none");
    if (!failMode.equals("none") && !failMode.equals("transient") && !failMode.equals("permanent")) {
      throw new SchedulerException(SchedulerException.Kind.INVALID_REQUEST, "failMode is invalid");
    }
    copy.put("failMode", failMode);
    values = Map.copyOf(copy);
  }

  public String reportName() {
    return values.get("reportName");
  }

  public String failMode() {
    return values.get("failMode");
  }

  public String canonical() {
    return "failMode=" + failMode() + ";reportName=" + reportName();
  }
}
