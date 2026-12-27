package vn.sccs.auth.service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sccs.identity.AccountRepository;
import vn.sccs.auth.entity.RevokedToken;
import vn.sccs.auth.repo.RevokedTokenRepository;
import vn.sccs.auth.view.LoginResponse;

@Service
public class AuthService {
    private final AccountRepository accounts;
    private final RevokedTokenRepository revoked;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String issuer;
    private final long ttl;
    private final String dummyHash;

    public AuthService(AccountRepository accounts, RevokedTokenRepository revoked,
        PasswordEncoder passwords, JwtEncoder encoder, @Value("${sccs.jwt.issuer}") String issuer,
        @Value("${sccs.jwt.ttl-seconds}") long ttl) {
        this.accounts = accounts; this.revoked = revoked; this.passwords = passwords;
        this.encoder = encoder; this.issuer = issuer; this.ttl = ttl;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }
    public LoginResponse login(String email, String password) {
        var account = accounts.findByEmail(email.trim().toLowerCase(Locale.ROOT));
        boolean matches = passwords.matches(password, account.map(a -> a.getPasswordHash()).orElse(dummyHash));
        if (!matches || account.isEmpty() || !account.get().isEnabled()) throw new BadCredentialsException("Invalid credentials");
        var a = account.get();
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(a.getId().toString())
            .issuedAt(now).expiresAt(now.plusSeconds(ttl)).id(UUID.randomUUID().toString())
            .claim("role", a.getRole().name()).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", ttl, a.getRole().name());
    }
    @Transactional
    public void logout(Jwt jwt) {
        revoked.save(new RevokedToken(jwt.getId(), jwt.getExpiresAt()));
    }
}
