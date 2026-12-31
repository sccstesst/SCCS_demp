package vn.sccs.otp.view;

import java.time.Instant;

public record OtpVerifyResponse(
    String challengeId,
    String purpose,
    String targetRef,
    boolean verified,
    Instant verifiedAt
) {}
