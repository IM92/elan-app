package rs.elan.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

class ApiDocsTest extends IntegrationTest {

    /** The frontend generates its API types from this file: `npm run generate:api`. */
    @Test
    void writesApiDescriptionForTheFrontend() throws Exception {
        var result = get("/v3/api-docs", new MockHttpSession());

        assertThat(result).hasStatusOk();
        Files.writeString(Path.of("target", "openapi.json"),
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
