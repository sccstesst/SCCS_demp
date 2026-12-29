package vn.sccs.identity.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @NotBlank @Size(max = 32) String studentCode,
    @NotBlank @Size(max = 120) String fullName,
    @NotBlank @Size(max = 20) String phone
) {}
