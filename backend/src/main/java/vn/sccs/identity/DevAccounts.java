package vn.sccs.identity;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("dev")
public class DevAccounts {
    @Bean CommandLineRunner seedDevAccounts(AccountRepository accounts, PasswordEncoder passwords) {
        return args -> {
            for (Role role : Role.values()) {
                String email = role.name().toLowerCase(java.util.Locale.ROOT) + "@sccs.test";
                if (accounts.findByEmail(email).isEmpty())
                    accounts.save(new Account(email, passwords.encode("SccsDemo123!"), role, true));
            }
        };
    }
}
