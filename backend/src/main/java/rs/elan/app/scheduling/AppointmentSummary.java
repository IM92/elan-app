package rs.elan.app.scheduling;

import java.util.List;

/**
 * Numbers for the owner.
 *
 * @param booked everything that was or still is going to happen, without holds, cancellations and no-shows
 * @param cancelled confirmed first and cancelled later, by the clinic or the client; released holds do not count
 * @param unclosed confirmed or arrived, but the time has passed and nobody said how it ended
 * @param openMinutes how long the clinic is open, which is whenever somebody works
 */
record AppointmentSummary(int booked, int completed, int cancelled, int noShows, int unclosed, long openMinutes,
        List<RoomUse> rooms) {

    /** @param usedMinutes with the cleaning, because nobody else can have the room then */
    record RoomUse(long roomId, String roomName, long usedMinutes) {
    }
}
