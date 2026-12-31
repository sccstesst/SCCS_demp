package vn.sccs.otp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import vn.sccs.otp.entity.OtpPurpose;

@Component
@ConditionalOnProperty(name = "sccs.otp.mail-enabled", havingValue = "true")
public class SmtpOtpEmailSender implements OtpEmailSender {
    private static final Logger log = LoggerFactory.getLogger(SmtpOtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpOtpEmailSender(JavaMailSender mailSender, @Value("${sccs.otp.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void sendOtp(String challengeId, String recipientEmail, OtpPurpose purpose, String otpCode, long ttlSeconds) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(from);
        msg.setTo(recipientEmail);
        msg.setSubject("[SCCS] Ma xac thuc OTP");
        msg.setText(
            "Ma OTP cua ban la: " + otpCode + "\n"
                + "Muc dich: " + purpose.name() + "\n"
                + "Ma co hieu luc trong " + (ttlSeconds / 60) + " phut. Khong chia se ma nay cho bat ky ai."
        );
        mailSender.send(msg);
        log.info("OTP email dispatched via SMTP for challengeId={} purpose={} recipient={}",
            challengeId, purpose, EmailMasker.mask(recipientEmail));
    }
}
