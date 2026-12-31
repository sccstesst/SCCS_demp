package vn.sccs.otp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vn.sccs.otp.entity.OtpPurpose;

@Component
@ConditionalOnProperty(name = "sccs.otp.mail-enabled", havingValue = "false", matchIfMissing = true)
public class NoopOtpEmailSender implements OtpEmailSender {
    private static final Logger log = LoggerFactory.getLogger(NoopOtpEmailSender.class);

    @Override
    public void sendOtp(String challengeId, String recipientEmail, OtpPurpose purpose, String otpCode, long ttlSeconds) {
        // Never log plaintext OTP code.
        log.info("OTP dispatch simulated (mail disabled) for challengeId={} purpose={} recipient={} ttlSeconds={}",
            challengeId, purpose, EmailMasker.mask(recipientEmail), ttlSeconds);
    }
}
