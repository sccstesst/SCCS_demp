package vn.sccs.otp.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.sccs.otp.entity.OtpPurpose;

public record OtpRequest(
    @NotNull OtpPurpose purpose,
    @Size(max = 100) String targetRef
) {}
