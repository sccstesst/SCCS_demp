package vn.sccs.otp.service;

import vn.sccs.otp.entity.OtpPurpose;

public interface OtpEmailSender {
    void sendOtp(String challengeId, String recipientEmail, OtpPurpose purpose, String otpCode, long ttlSeconds);
}
