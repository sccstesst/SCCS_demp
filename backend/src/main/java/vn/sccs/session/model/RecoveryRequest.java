package vn.sccs.session.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.sccs.session.entity.RecoveryAction;

public record RecoveryRequest(
    @NotNull RecoveryAction action,
    @Size(max = 255) String note
) {}
