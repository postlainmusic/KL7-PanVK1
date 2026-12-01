package com.postlain.platform;

import java.util.Set;

public final class FoundationContractTest {
  private static int assertions;
  private static void check(boolean value) {
    assertions++;
    if (!value) throw new AssertionError("Foundation assertion " + assertions);
  }
  private static void rejects(Runnable operation) {
    boolean failed = false;
    try { operation.run(); }
    catch (IllegalArgumentException | IllegalStateException e) { failed = true; }
    check(failed);
  }
  public static void main(String[] args) {
    FoundationContract current = FoundationContract.current();
    check(current.supports(new FoundationContract(1, 0, Set.of())));
    check(!current.supports(new FoundationContract(2, 0, Set.of())));
    check(!current.supports(new FoundationContract(1, 1, Set.of())));
    check(!current.supports(new FoundationContract(1, 0, Set.of("gpu.render"))));
    FoundationContract provider = new FoundationContract(1, 2, Set.of("gpu.render", "cinema.local"));
    check(provider.supports(new FoundationContract(1, 1, Set.of("gpu.render"))));
    check(!provider.supports(new FoundationContract(1, 2, Set.of("gpu.execute"))));
    rejects(() -> provider.require(new FoundationContract(3, 0, Set.of())));
    rejects(() -> new FoundationContract(0, 0, Set.of()));
    rejects(() -> new FoundationContract(1, -1, Set.of()));
    rejects(() -> new FoundationContract(1, 0, Set.of("../invalid")));
    rejects(() -> new FoundationContract(1, 0, null));
    var denied = FoundationOperations.Outcome.<String>failure(
        FoundationOperations.ErrorCode.REQUIRES_CONSENT, "Permission not granted");
    check(!denied.successful());
    check(denied.error() == FoundationOperations.ErrorCode.REQUIRES_CONSENT);
    rejects(denied::value);
    rejects(() -> FoundationOperations.Outcome.failure(
        FoundationOperations.ErrorCode.NOT_READY, ""));
    var success = FoundationOperations.Outcome.success(
        new FoundationOperations.GraphicsDevice("vulkan", "mali-g57", "stock", false));
    check(success.successful());
    check(!success.value().verified());
    check("stock".equals(success.value().driver()));
    rejects(() -> new FoundationOperations.GraphicsDevice("", "mali", "stock", false));
    System.out.println("POSTLAIN FOUNDATION CONTRACTS: PASS (" + assertions + " assertions)");
  }
}
