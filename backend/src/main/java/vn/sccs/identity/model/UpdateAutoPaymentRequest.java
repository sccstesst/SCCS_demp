package vn.sccs.identity.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UpdateAutoPaymentRequest(
    @NotNull Boolean enabled,
    @NotBlank String challengeId,
    @NotBlank @Pattern(regexp = "\\d{6}", message = "OTP code must be 6 digits") String otpCode
) {}
