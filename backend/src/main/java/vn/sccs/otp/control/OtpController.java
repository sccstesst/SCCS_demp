package vn.sccs.otp.control;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.otp.model.OtpRequest;
import vn.sccs.otp.model.OtpVerifyRequest;
import vn.sccs.otp.service.OtpService;
import vn.sccs.otp.view.OtpChallengeResponse;
import vn.sccs.otp.view.OtpVerifyResponse;

@RestController
@RequestMapping("/api/otp")
public class OtpController {
    private final OtpService otpService;

    public OtpController(OtpService otpService) {
        this.otpService = otpService;
    }

    @PostMapping("/request")
    @ResponseStatus(HttpStatus.CREATED)
    public OtpChallengeResponse requestOtp(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OtpRequest request) {
        return otpService.requestOtp(Long.valueOf(jwt.getSubject()), request.purpose(), request.targetRef());
    }

    @PostMapping("/verify")
    public OtpVerifyResponse verifyOtp(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OtpVerifyRequest request) {
        return otpService.verifyOtp(
            Long.valueOf(jwt.getSubject()),
            request.challengeId(),
            request.otpCode(),
            request.purpose()
        );
    }
}
