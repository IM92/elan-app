package rs.elan.app.common;

import java.util.ArrayList;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    /**
     * Responses always contain every field, with null where there is no value. Saying so keeps
     * the generated frontend types free of needless "maybe undefined". Request records state
     * their required fields through validation annotations instead.
     */
    @Bean
    OpenApiCustomizer responseFieldsAreAlwaysPresent() {
        return api -> api.getComponents().getSchemas().forEach((name, schema) -> {
            if (!name.endsWith("Request") && schema.getProperties() != null) {
                schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
            }
        });
    }
}
