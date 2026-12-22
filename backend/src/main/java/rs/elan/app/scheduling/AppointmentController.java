package rs.elan.app.scheduling;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.common.StaffPrincipal;

/** The calendar is visible to all staff. Reception and administrators book; doctors approve. */
@RestController
@RequestMapping("/api")
class AppointmentController {

    private static final String CAN_BOOK = "hasAnyRole('ADMIN', 'RECEPTION')";

    record SlotResponse(Instant startsAt, long staffId, String staffName) {
    }

    record Period(Instant startsAt, Instant endsAt) {
    }

    record WorkingTimeResponse(long staffId, String staffName, List<Period> periods) {
    }

    record HoldRequest(
            @NotNull(message = "{validation.required}") Long clientId,
            @NotNull(message = "{validation.required}") Long treatmentId,
            @NotNull(message = "{validation.required}") Long staffId,
            @NotNull(message = "{validation.required}") Instant startsAt,
            @NotNull(message = "{validation.required}") AppointmentSource source) {
    }

    record MoveRequest(
            @NotNull(message = "{validation.required}") Long staffId,
            @NotNull(message = "{validation.required}") Instant startsAt,
            @NotNull(message = "{validation.required}") Long version,
            @Schema(description = "True when the client already knows; left out means that somebody has to tell them")
            Boolean clientInformed) {
    }

    record CancelRequest(
            @Schema(description = "True when it is the client who cancels, so nobody has to tell them")
            boolean byClient) {
    }

    record ClientNoticeResponse(String clientName, @Schema(types = {"string", "null"}) String phone,
            @Schema(description = "Ready to be read out or sent, in the client's language") String text,
            @Schema(description = "The free slots that the text names") List<SlotResponse> offers) {
    }

    record SameDayApprovalRequest(
            @NotNull(message = "{validation.required}") Long clientId,
            @NotNull(message = "{validation.required}") Long treatmentId,
            @NotNull(message = "{validation.required}") LocalDate day) {
    }

    record SameDayApprovalResponse(long id, long clientId, long treatmentId, LocalDate day, long approvedBy,
            Instant approvedAt) {

        static SameDayApprovalResponse of(SameDayApproval approval) {
            return new SameDayApprovalResponse(approval.getId(), approval.getClientId(), approval.getTreatmentId(),
                    approval.getDay(), approval.getApprovedBy(), approval.getApprovedAt());
        }
    }

    private final AvailabilityService availability;
    private final BookingService bookings;
    private final SummaryService summaries;
    private final ClientNoticeService notices;

    AppointmentController(AvailabilityService availability, BookingService bookings, SummaryService summaries,
            ClientNoticeService notices) {
        this.availability = availability;
        this.bookings = bookings;
        this.summaries = summaries;
        this.notices = notices;
    }

    private static SlotResponse toResponse(Slot slot) {
        return new SlotResponse(slot.startsAt(), slot.staff().getId(), slot.staff().getFullName());
    }

    @GetMapping("/availability")
    @PreAuthorize(CAN_BOOK)
    List<SlotResponse> availability(@RequestParam long treatmentId, @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @Parameter(description = "The appointment being moved; its own slot counts as free")
            @RequestParam(required = false) Long movingAppointmentId) {
        return availability.freeSlots(treatmentId, new DateRange(from, to), movingAppointmentId).stream()
                .map(AppointmentController::toResponse)
                .toList();
    }

    /** The people the calendar shows and when they work. */
    @GetMapping("/working-times")
    List<WorkingTimeResponse> workingTimes(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return availability.workingTimes(new DateRange(from, to)).entrySet().stream()
                .map(entry -> new WorkingTimeResponse(entry.getKey().getId(), entry.getKey().getFullName(),
                        entry.getValue().stream().map(time -> new Period(time.start(), time.end())).toList()))
                .toList();
    }

    @GetMapping("/appointments")
    List<AppointmentResponse> list(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return bookings.list(new DateRange(from, to));
    }

    /** For somebody who calls and asks when their appointment is. */
    @GetMapping("/clients/{clientId}/appointments")
    @PreAuthorize(CAN_BOOK)
    List<AppointmentResponse> ofClient(@PathVariable long clientId) {
        return bookings.ofClient(clientId);
    }

    @GetMapping("/appointments/unseen")
    @PreAuthorize(CAN_BOOK)
    List<AppointmentResponse> unseen() {
        return bookings.unseen();
    }

    @PostMapping("/appointments/{id}/seen")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse seen(@PathVariable long id) {
        return bookings.markSeen(id);
    }

    /** Confirmed, but the person is not working then or the clinic is closed. */
    @GetMapping("/appointments/impossible")
    @PreAuthorize(CAN_BOOK)
    List<AppointmentResponse> impossible() {
        return notices.impossible();
    }

    /** Cancelled or moved by the clinic, and the client has not been told yet. */
    @GetMapping("/appointments/to-inform")
    @PreAuthorize(CAN_BOOK)
    List<AppointmentResponse> toInform() {
        return notices.toInform();
    }

    /** What to tell the client about this appointment. Nothing is sent. */
    @GetMapping("/appointments/{id}/client-notice")
    @PreAuthorize(CAN_BOOK)
    ClientNoticeResponse clientNotice(@PathVariable long id) {
        var notice = notices.noticeFor(id);
        return new ClientNoticeResponse(notice.client().getFullName(), notice.client().getPhone(), notice.text(),
                notice.offers().stream().map(AppointmentController::toResponse).toList());
    }

    @PostMapping("/appointments/{id}/informed")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse informed(@PathVariable long id) {
        return bookings.markInformed(id);
    }

    @GetMapping("/appointments/summary")
    @PreAuthorize("hasRole('ADMIN')")
    AppointmentSummary summary(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return summaries.summary(new DateRange(from, to));
    }

    @PostMapping("/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse hold(@Valid @RequestBody HoldRequest request,
            @AuthenticationPrincipal StaffPrincipal principal) {
        return bookings.hold(request.clientId(), request.treatmentId(), request.staffId(), request.startsAt(),
                request.source(), principal.id());
    }

    @PostMapping("/appointments/{id}/confirm")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse confirm(@PathVariable long id) {
        return bookings.confirm(id);
    }

    @PutMapping("/appointments/{id}/slot")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse move(@PathVariable long id, @Valid @RequestBody MoveRequest request) {
        return bookings.move(id, request.staffId(), request.startsAt(), request.version(),
                Boolean.TRUE.equals(request.clientInformed()));
    }

    @PostMapping("/appointments/{id}/check-in")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse checkIn(@PathVariable long id) {
        return bookings.checkIn(id);
    }

    /** Whoever is in the room can say that the visit is over. */
    @PostMapping("/appointments/{id}/complete")
    AppointmentResponse complete(@PathVariable long id) {
        return bookings.complete(id);
    }

    @PostMapping("/appointments/{id}/cancel")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse cancel(@PathVariable long id, @RequestBody(required = false) CancelRequest request) {
        return bookings.cancel(id, request != null && request.byClient());
    }

    @PostMapping("/appointments/{id}/no-show")
    @PreAuthorize(CAN_BOOK)
    AppointmentResponse noShow(@PathVariable long id) {
        return bookings.markNoShow(id);
    }

    @PostMapping("/same-day-approvals")
    @PreAuthorize("hasRole('DOCTOR')")
    SameDayApprovalResponse approveSameDay(@Valid @RequestBody SameDayApprovalRequest request,
            @AuthenticationPrincipal StaffPrincipal principal) {
        return SameDayApprovalResponse.of(bookings.approveSameDay(request.clientId(), request.treatmentId(),
                request.day(), principal.id()));
    }
}
