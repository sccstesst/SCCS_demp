package vn.sccs.identity.view;

public record AutoPaymentResponse(
    Long accountId,
    boolean autoPaymentEnabled
) {}
