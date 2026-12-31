package vn.sccs.session.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StartSessionRequest(
    @NotBlank @Size(max = 64) String cabinetId,
    @Size(max = 64) String accessGrantRef
) {}
