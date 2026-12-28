package io.github.systemsdesignchallenger.search.domain;

public final class AclPolicy {
  private AclPolicy() {}

  public static boolean canRead(TenantId callerTenant, TenantId productTenant, Visibility visibility, boolean deleted) {
    if (deleted) {
      return false;
    }
    if (visibility == Visibility.PUBLIC) {
      return true;
    }
    return callerTenant.equals(productTenant);
  }

  public static boolean canEdit(TenantId callerTenant, TenantId productTenant, String role) {
    return "EDITOR".equals(role) && callerTenant.equals(productTenant);
  }
}
