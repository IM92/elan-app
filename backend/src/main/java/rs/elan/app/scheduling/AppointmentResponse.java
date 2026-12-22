package rs.elan.app.scheduling;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

record AppointmentResponse(long id, long clientId, String clientName, long treatmentId, String treatmentName,
        long staffId, String staffName, long roomId, String roomName,
        @Schema(types = {"integer", "null"}) Long deviceId,
        @Schema(types = {"string", "null"}) String deviceName,
        Instant startsAt, Instant endsAt, Instant blockedUntil, Instant staffBlockedUntil,
        AppointmentStatus status, @Schema(types = {"string", "null"}) Instant expiresAt,
        AppointmentSource source,
        @Schema(description = "Booked, moved or cancelled by the client, and nobody at the reception has noticed it yet")
        boolean unseen,
        @Schema(types = {"string", "null"}, description = "What the client did last without the reception")
        ClientAction clientAction,
        @Schema(description = "Cancelled or moved by the clinic, and nobody has told the client yet")
        boolean informClient,
        long version) {

    static AppointmentResponse of(Appointment a) {
        return new AppointmentResponse(a.getId(), a.getClient().getId(), a.getClient().getFullName(),
                a.getTreatment().getId(), a.getTreatment().getName(), a.getStaff().getId(),
                a.getStaff().getFullName(), a.getRoom().getId(), a.getRoom().getName(),
                a.getDevice() == null ? null : a.getDevice().getId(),
                a.getDevice() == null ? null : a.getDevice().getName(), a.getStartsAt(), a.getEndsAt(),
                a.getBlockedUntil(), a.getStaffBlockedUntil(), a.getStatus(), a.getExpiresAt(), a.getSource(),
                a.isUnseen(), a.getClientAction(), a.isInformClient(), a.getVersion());
    }
}
