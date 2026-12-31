package vn.sccs.otp.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OtpConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
