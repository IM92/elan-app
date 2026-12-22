package rs.elan.app.stock;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import rs.elan.app.IntegrationTest;
import rs.elan.app.common.ClinicTime;

class StockTest extends IntegrationTest {

    private static final LocalDate TODAY = LocalDate.now(ClinicTime.ZONE);

    private MockHttpSession nurse;

    @BeforeEach
    void setUp() {
        insertStaff("sestra", "NURSE");
        insertStaff("doktor", "DOCTOR");
        nurse = loggedIn("sestra");
        assertThat(post("", "{\"name\": \"Igle\", \"unit\": \"komad\", \"minimum\": 5}")).hasStatus(201);
    }

    @Test
    void anItemIsLowOnceItReachesItsMinimumAndExpiredDeliveriesDoNotCount() {
        assertThat(deliver(6, null)).bodyJson().isLenientlyEqualTo("{\"usable\": 6, \"low\": false}");
        assertThat(post("/1/use", "{\"quantity\": 1}")).bodyJson()
                .isLenientlyEqualTo("{\"usable\": 5, \"low\": true}");
        assertThat(deliver(10, TODAY.minusDays(1))).bodyJson().isLenientlyEqualTo("{\"usable\": 5, \"low\": true}");
    }

    @Test
    void deliveriesWarnBeforeTheyExpire() {
        deliver(1, TODAY.minusDays(1));
        deliver(2, TODAY);
        deliver(3, TODAY.plusDays(30));
        deliver(4, TODAY.plusDays(31));
        deliver(5, null);

        assertThat(get("/api/stock", nurse)).hasStatusOk().bodyJson().extractingPath("[0].batches[*].expiry").asArray()
                .containsExactly("EXPIRED", "SOON", "SOON", "FINE", "FINE");
    }

    @Test
    void whatExpiresFirstIsUsedFirstAndExpiredStockNever() {
        deliver(4, null);
        deliver(3, TODAY.plusDays(10));
        deliver(9, TODAY.minusDays(1));

        assertThat(post("/1/use", "{\"quantity\": 5}")).hasStatusOk().bodyJson()
                .extractingPath("batches[*].quantity").asArray().containsExactly(9, 2);
        assertThat(post("/1/use", "{\"quantity\": 3}")).hasStatus(409);
        assertThat(quantities()).containsExactly(2, 0, 9);
    }

    @Test
    void simultaneousUseNeverTakesMoreThanThereIs() throws Exception {
        deliver(5, null);
        List<Callable<Integer>> uses = IntStream.range(0, 8).<Callable<Integer>>mapToObj(
                i -> () -> post("/1/use", "{\"quantity\": 1}").getResponse().getStatus()).toList();

        try (var executor = Executors.newFixedThreadPool(8)) {
            List<Integer> statuses = executor.invokeAll(uses).stream().map(f -> f.resultNow()).toList();
            assertThat(statuses).filteredOn(status -> status == 200).hasSize(5);
            assertThat(statuses).filteredOn(status -> status == 409).hasSize(3);
        }
        assertThat(quantities()).containsExactly(0);
    }

    @Test
    void correctionsAreAuditedAndNeedTheLatestVersion() {
        deliver(5, null);
        String correction = "{\"quantity\": 3, \"expiresOn\": null, \"version\": 0}";

        assertThat(send(HttpMethod.PUT, "/api/stock/deliveries/1", correction, nurse)).hasStatusOk();
        assertThat(send(HttpMethod.PUT, "/api/stock/deliveries/1", correction, nurse)).hasStatus(409);
        assertThat(jdbc.sql("SELECT changes::text FROM audit_log WHERE entity_type = 'STOCK_BATCH' AND action = 'UPDATED'")
                .query(String.class).single()).isEqualTo("{\"quantity\": {\"to\": \"3\", \"from\": \"5\"}}");
    }

    @Test
    void namesAreUniqueAndInactiveItemsRaiseNoAlertAndTakeNoDeliveries() {
        assertThat(post("", "{\"name\": \"Igle\", \"unit\": \"komad\", \"minimum\": 5}")).hasStatus(409);
        assertThat(send(HttpMethod.PUT, "/api/stock/1", """
                {"item": {"name": "Igle", "unit": "komad", "minimum": 5}, "active": false, "version": 0}""", nurse))
                .hasStatusOk().bodyJson().extractingPath("low").isEqualTo(false);
        assertThat(deliver(1, null)).hasStatus(409);
    }

    @Test
    void doctorsDoNotSeeTheStock() {
        assertThat(get("/api/stock", loggedIn("doktor"))).hasStatus(403);
    }

    private MvcTestResult deliver(int quantity, LocalDate expiresOn) {
        return post("/1/deliveries", "{\"quantity\": %d, \"expiresOn\": %s}"
                .formatted(quantity, expiresOn == null ? null : "\"" + expiresOn + "\""));
    }

    private MvcTestResult post(String path, String json) {
        return send(HttpMethod.POST, "/api/stock" + path, json, nurse);
    }

    private List<Integer> quantities() {
        return jdbc.sql("SELECT quantity FROM stock_batch ORDER BY id").query(Integer.class).list();
    }
}
