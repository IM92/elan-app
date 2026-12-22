package rs.elan.app.reminders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import rs.elan.app.common.ClinicTime;
import rs.elan.app.integrations.EmailClient;
import rs.elan.app.integrations.NotDeliveredException;
import rs.elan.app.integrations.SmsClient;
import rs.elan.app.integrations.WhatsAppClient;
import rs.elan.app.scheduling.SchedulingTest;

class ReminderTest extends SchedulingTest {

    private static final String PHONE = "+38160555777";

    @MockitoBean
    private WhatsAppClient whatsApp;

    @MockitoBean
    private SmsClient sms;

    @MockitoBean
    private EmailClient email;

    @Autowired
    private ReminderService service;

    private long appointment;

    @BeforeEach
    void bookAna() {
        jdbc.sql("UPDATE client SET phone = ?, email = 'ana@example.com', reminder_consent_at = now() WHERE id = ?")
                .params(PHONE, ana).update();
        appointment = confirmed(ana, consultation, doctor, "10:00");
    }

    @Test
    void remindsOnceADayAheadAndSaysNothingAboutTheTreatment() {
        startsIn(Duration.ofHours(25));
        service.sendDue();
        verifyNoInteractions(whatsApp);

        startsIn(Duration.ofHours(23));
        service.sendDue();
        service.sendDue();

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(whatsApp, times(1)).send(eq(PHONE), text.capture());
        assertThat(text.getValue()).contains("Podsećamo Vas", timeOfAppointment()).doesNotContain("Konsultacija", "Ana");
        verifyNoInteractions(sms, email);
        assertThat(get(path(), reception)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"enabled": true, "consent": true, "reachable": true,
                 "reminders": [{"kind": "DAY_BEFORE", "status": "SENT", "channel": "WHATSAPP"}]}""");
    }

    @Test
    void severalJobsAtOnceSendOneReminder() throws Exception {
        startsIn(Duration.ofHours(23));
        List<Callable<Void>> jobs = Stream.generate(() -> (Callable<Void>) () -> {
            service.sendDue();
            return null;
        }).limit(6).toList();
        try (var executor = Executors.newFixedThreadPool(6)) {
            for (var job : executor.invokeAll(jobs)) {
                job.get();
            }
        }

        verify(whatsApp, times(1)).send(any(), any());
    }

    @Test
    void neverWithoutConsentOrAfterACancellation() {
        startsIn(Duration.ofHours(23));
        jdbc.sql("UPDATE client SET reminder_consent_at = NULL, marketing_consent_at = now()").update();
        service.sendDue();
        assertThat(get(path(), reception)).bodyJson().extractingPath("consent").isEqualTo(false);

        jdbc.sql("UPDATE client SET reminder_consent_at = now()").update();
        action(appointment, "cancel");
        service.sendDue();

        verifyNoInteractions(whatsApp, sms, email);
    }

    @Test
    void aMovedAppointmentIsRemindedOfItsNewTime() {
        startsIn(Duration.ofHours(22));
        service.sendDue();
        startsIn(Duration.ofHours(23));
        service.sendDue();

        verify(whatsApp, times(2)).send(eq(PHONE), anyString());
    }

    @Test
    void aSecondReminderComesOnlyBeforeTheFirstVisit() {
        long second = confirmed(ana, laserAllowed(), doctor, "11:00");
        startsIn(Duration.ofMinutes(70));
        shift(second, Duration.between(at("11:00"), Instant.now().plus(Duration.ofMinutes(119))).toSeconds() + " seconds");
        service.sendDue();

        verify(whatsApp, times(1)).send(eq(PHONE), contains("prvoj poseti"));
    }

    @Test
    void nothingIsSentWhenItIsAlmostTime() {
        startsIn(Duration.ofMinutes(50));
        service.sendDue();

        verifyNoInteractions(whatsApp, sms, email);
    }

    @Test
    void goesOnToSmsAndThenToEmailWhenAChannelRefuses() {
        startsIn(Duration.ofHours(23));
        doThrow(new NotDeliveredException("no")).when(whatsApp).send(any(), any());
        doThrow(new NotDeliveredException("no")).when(sms).send(any(), any());
        service.sendDue();

        verify(sms).send(eq(PHONE), anyString());
        verify(email).send(eq("ana@example.com"), eq("Podsetnik za Vaš termin u ÉLAN Institutu"), anyString());
        assertThat(get(path(), reception)).bodyJson().extractingPath("reminders[0].channel").isEqualTo("EMAIL");
    }

    @Test
    void afterThreeRefusalsTheReceptionIsAskedToCallOnce() {
        startsIn(Duration.ofHours(23));
        jdbc.sql("UPDATE client SET email = NULL").update();
        doThrow(new NotDeliveredException("no")).when(whatsApp).send(any(), any());
        doThrow(new NotDeliveredException("no")).when(sms).send(any(), any());

        service.sendDue();
        service.sendDue();
        verify(sms, times(1)).send(any(), any());
        for (int i = 0; i < 4; i++) {
            jdbc.sql("UPDATE reminder SET last_attempt_at = now() - interval '6 minutes'").update();
            service.sendDue();
        }

        verify(sms, times(3)).send(any(), any());
        assertThat(get("/api/tasks", reception)).bodyJson().isLenientlyEqualTo("""
                [{"title": "Pozovite klijenta: podsetnik nije stigao", "assignedRole": "RECEPTION",
                  "createdBy": null, "createdByName": null}]""");
        assertThat(body(get("/api/tasks", reception))).contains("Ana Test, termin:");
    }

    /** A timeout can mean that the message arrived all the same. */
    @Test
    void whenDeliveryIsUncertainNothingElseIsSent() {
        startsIn(Duration.ofHours(23));
        doThrow(new IllegalStateException("timeout")).when(whatsApp).send(any(), any());
        service.sendDue();
        service.sendDue();

        verify(whatsApp, times(1)).send(any(), any());
        verify(sms, never()).send(any(), any());
        assertThat(get(path(), reception)).bodyJson().extractingPath("reminders[0].status").isEqualTo("FAILED");
        assertThat(body(get("/api/tasks", reception))).contains("Ana Test");
    }

    @Test
    void aReminderInterruptedByACrashIsNotSentAgain() {
        startsIn(Duration.ofHours(23));
        service.sendDue();
        jdbc.sql("""
                UPDATE reminder SET status = 'SENDING', channel = NULL,
                    last_attempt_at = now() - interval '20 minutes'""").update();
        service.sendDue();

        verify(whatsApp, times(1)).send(any(), any());
        assertThat(body(get("/api/tasks", reception))).contains("Ana Test");
    }

    @ParameterizedTest
    @CsvSource({"en, This is a reminder", "ru, Напоминаем о Вашей записи", "uk, Нагадуємо про Ваш запис"})
    void speaksTheLanguageOfTheClient(String language, String expected) {
        startsIn(Duration.ofHours(23));
        jdbc.sql("UPDATE client SET preferred_language = ?").param(language).update();
        service.sendDue();

        verify(whatsApp).send(eq(PHONE), contains(expected));
    }

    @Test
    void doctorsAndNursesDoNotSeeReminders() {
        assertThat(get(path(), loggedIn("doktor"))).hasStatus(403);
    }

    private String path() {
        return "/api/appointments/" + appointment + "/reminders";
    }

    /** A second treatment on the same day needs a doctor's approval. */
    private long laserAllowed() {
        jdbc.sql("""
                INSERT INTO same_day_approval (client_id, treatment_id, day, approved_by, approved_at)
                VALUES (?, ?, ?, ?, now())""").params(ana, laser, MONDAY, doctor).update();
        return laser;
    }

    private void startsIn(Duration duration) {
        Instant current = jdbc.sql("SELECT starts_at FROM appointment WHERE id = ?").param(appointment)
                .query(OffsetDateTime.class).single().toInstant();
        shift(appointment, Duration.between(current, Instant.now().plus(duration)).toSeconds() + " seconds");
    }

    private String timeOfAppointment() {
        return jdbc.sql("SELECT starts_at FROM appointment WHERE id = ?").param(appointment)
                .query(OffsetDateTime.class).single().atZoneSameInstant(ClinicTime.ZONE)
                .format(DateTimeFormatter.ofPattern("HH:mm"));
    }
}
