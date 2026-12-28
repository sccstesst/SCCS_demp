package vn.sccs.auth.config;

import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import vn.sccs.identity.AccountRepository;
import vn.sccs.auth.repo.RevokedTokenRepository;

@Configuration
public class JwtConfig {
    @Bean SecretKey jwtKey(@Value("${sccs.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("SCCS_JWT_SECRET must contain at least 32 bytes");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
    @Bean JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }
    @Bean JwtDecoder jwtDecoder(SecretKey key, RevokedTokenRepository revoked,
            AccountRepository accounts, @Value("${sccs.jwt.issuer}") String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> active = jwt -> {
            try {
                if (jwt.getId() == null || jwt.getExpiresAt() == null || revoked.existsById(jwt.getId()))
                    return invalid();
                var account = accounts.findById(Long.valueOf(jwt.getSubject()));
                if (account.isEmpty() || !account.get().isEnabled()
                        || !account.get().getRole().name().equals(jwt.getClaimAsString("role")))
                    return invalid();
                return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException e) { return invalid(); }
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer), active));
        return decoder;
    }
    private OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token is no longer valid", null));
    }
}
