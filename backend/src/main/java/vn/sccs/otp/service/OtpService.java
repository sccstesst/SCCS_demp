package vn.sccs.otp.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.otp.entity.OtpChallenge;
import vn.sccs.otp.entity.OtpPurpose;
import vn.sccs.otp.repo.OtpChallengeRepository;
import vn.sccs.otp.view.OtpChallengeResponse;
import vn.sccs.otp.view.OtpVerifyResponse;

@Service
public class OtpService {
    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    private final OtpChallengeRepository challenges;
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final OtpEmailSender emailSender;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final long ttlSeconds;
    private final int maxAttempts;
    private final int codeLength;

    public OtpService(
            OtpChallengeRepository challenges,
            AccountRepository accounts,
            PasswordEncoder passwords,
            OtpEmailSender emailSender,
            Clock clock,
            @Value("${sccs.otp.ttl-seconds:300}") long ttlSeconds,
            @Value("${sccs.otp.max-attempts:5}") int maxAttempts,
            @Value("${sccs.otp.code-length:6}") int codeLength) {
        this.challenges = challenges;
        this.accounts = accounts;
        this.passwords = passwords;
        this.emailSender = emailSender;
        this.clock = clock;
        this.ttlSeconds = ttlSeconds;
        this.maxAttempts = maxAttempts;
        this.codeLength = codeLength;
    }

    @Transactional
    public OtpChallengeResponse requestOtp(Long accountId, OtpPurpose purpose, String targetRef) {
        Account account = accounts.findById(accountId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        if (!account.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is disabled");
        }

        Instant now = clock.instant();
        List<OtpChallenge> previous = challenges
            .findByAccountIdAndPurposeAndUsedAtIsNullAndInvalidatedAtIsNull(accountId, purpose);
        for (OtpChallenge old : previous) {
            old.invalidate(now);
        }
        if (!previous.isEmpty()) {
            challenges.saveAll(previous);
        }

        String normalizedRef = targetRef == null || targetRef.isBlank() ? null : targetRef.trim();
        String code = generateNumericCode();
        String challengeId = UUID.randomUUID().toString();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        OtpChallenge challenge = new OtpChallenge(
            challengeId,
            accountId,
            purpose,
            normalizedRef,
            passwords.encode(code),
            expiresAt,
            maxAttempts,
            now
        );
        challenges.save(challenge);

        emailSender.sendOtp(challengeId, account.getEmail(), purpose, code, ttlSeconds);
        log.info("OTP challenge created: challengeId={} accountId={} purpose={}", challengeId, accountId, purpose);

        return new OtpChallengeResponse(
            challengeId,
            purpose.name(),
            normalizedRef,
            EmailMasker.mask(account.getEmail()),
            expiresAt,
            maxAttempts
        );
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public OtpVerifyResponse verifyOtp(Long accountId, String challengeId, String code, OtpPurpose expectedPurpose) {
        OtpChallenge challenge = challenges.findById(challengeId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP challenge is invalid"));

        if (!challenge.getAccountId().equals(accountId) || challenge.getPurpose() != expectedPurpose) {
            log.warn("OTP verification rejected (scope mismatch): challengeId={} accountId={} expectedPurpose={}",
                challengeId, accountId, expectedPurpose);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP challenge does not match request");
        }

        if (challenge.isUsed()) {
            log.warn("OTP verification rejected (already used): challengeId={} accountId={}", challengeId, accountId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP has already been used");
        }

        if (challenge.isInvalidated()) {
            if (challenge.getAttempts() >= challenge.getMaxAttempts()) {
                log.warn("OTP verification rejected (max attempts exceeded): challengeId={} accountId={}",
                    challengeId, accountId);
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "OTP attempt limit exceeded");
            }
            log.warn("OTP verification rejected (invalidated): challengeId={} accountId={}", challengeId, accountId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP is no longer valid");
        }

        Instant now = clock.instant();
        if (!now.isBefore(challenge.getExpiresAt())) {
            challenge.invalidate(now);
            challenges.save(challenge);
            log.warn("OTP verification rejected (expired): challengeId={} accountId={}", challengeId, accountId);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP has expired");
        }

        if (challenge.getAttempts() >= challenge.getMaxAttempts()) {
            challenge.invalidate(now);
            challenges.save(challenge);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "OTP attempt limit exceeded");
        }

        String candidate = code == null ? "" : code.trim();
        if (!passwords.matches(candidate, challenge.getCodeHash())) {
            boolean locked = challenge.recordFailedAttempt(now);
            challenges.save(challenge);
            log.warn("OTP verification failed (wrong code): challengeId={} accountId={} attempts={}/{}",
                challengeId, accountId, challenge.getAttempts(), challenge.getMaxAttempts());
            if (locked) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "OTP attempt limit exceeded");
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid OTP code");
        }

        challenge.markUsed(now);
        challenges.save(challenge);
        log.info("OTP verified successfully: challengeId={} accountId={} purpose={}",
            challengeId, accountId, challenge.getPurpose());

        return new OtpVerifyResponse(
            challenge.getId(),
            challenge.getPurpose().name(),
            challenge.getTargetRef(),
            true,
            now
        );
    }

    private String generateNumericCode() {
        StringBuilder sb = new StringBuilder(codeLength);
        for (int i = 0; i < codeLength; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }
}
