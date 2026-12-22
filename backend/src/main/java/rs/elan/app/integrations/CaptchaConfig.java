package rs.elan.app.integrations;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class CaptchaConfig {

    /** Accepts everybody until the clinic chooses a CAPTCHA provider for its website. */
    @Bean
    CaptchaVerifier captchaVerifier() {
        return token -> true;
    }
}
