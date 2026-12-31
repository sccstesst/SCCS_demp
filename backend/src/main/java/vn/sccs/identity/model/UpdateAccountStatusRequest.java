package vn.sccs.identity.model;

import jakarta.validation.constraints.NotNull;

public record UpdateAccountStatusRequest(
    @NotNull Boolean enabled
) {}
