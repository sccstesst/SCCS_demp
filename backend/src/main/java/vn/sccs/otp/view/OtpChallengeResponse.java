package vn.sccs.otp.view;

import java.time.Instant;

public record OtpChallengeResponse(
    String challengeId,
    String purpose,
    String targetRef,
    String maskedEmail,
    Instant expiresAt,
    int maxAttempts
) {}
