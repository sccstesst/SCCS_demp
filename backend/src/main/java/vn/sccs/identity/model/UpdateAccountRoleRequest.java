package vn.sccs.identity.model;

import jakarta.validation.constraints.NotNull;
import vn.sccs.identity.Role;

public record UpdateAccountRoleRequest(
    @NotNull Role role
) {}
