package vn.sccs.otp.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import vn.sccs.otp.entity.OtpPurpose;

public record OtpVerifyRequest(
    @NotBlank String challengeId,
    @NotNull OtpPurpose purpose,
    @NotBlank @Pattern(regexp = "\\d{6}", message = "OTP code must be 6 digits") String otpCode
) {}
