package rs.elan.app.scheduling;

import java.util.List;
import java.util.Map;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rs.elan.app.common.ApiException;

/** Treatments, rooms and devices. Nothing is deleted, because past appointments refer to them. */
@Service
@Transactional
public class CatalogService {

    private final TreatmentRepository treatments;
    private final RoomRepository rooms;
    private final DeviceRepository devices;

    CatalogService(TreatmentRepository treatments, RoomRepository rooms, DeviceRepository devices) {
        this.treatments = treatments;
        this.rooms = rooms;
        this.devices = devices;
    }

    @Transactional(readOnly = true)
    public Treatment treatment(long id) {
        return treatments.findById(id).orElseThrow(ApiException::notFound);
    }

    List<Treatment> treatments() {
        return treatments.findAllByOrderByName();
    }

    Treatment createTreatment(Treatment.Details details) {
        check(details);
        return treatments.saveAndFlush(new Treatment(details));
    }

    /** Existing appointments keep the times they were booked with. */
    Treatment updateTreatment(long id, Treatment.Details details, boolean active, long version) {
        check(details);
        Treatment treatment = treatments.findById(id).orElseThrow(ApiException::notFound);
        checkVersion(treatment.getVersion(), version, Treatment.class, id);
        treatment.update(details, active);
        return treatments.saveAndFlush(treatment);
    }

    /** Leaves treatments alone that already have a translation. */
    void addMissingTranslations(Map<String, Treatment.Translations> byName) {
        for (Treatment treatment : treatments.findAll()) {
            if (treatment.getTranslations().equals(Treatment.Translations.NONE) && byName.containsKey(treatment.getName())) {
                treatment.setTranslations(byName.get(treatment.getName()));
            }
        }
    }

    @Transactional(readOnly = true)
    List<Room> rooms() {
        return rooms.findAllByOrderByName();
    }

    Room createRoom(String name, String roomType) {
        return rooms.saveAndFlush(new Room(name, roomType));
    }

    Room updateRoom(long id, String name, String roomType, boolean active, long version) {
        Room room = rooms.findById(id).orElseThrow(ApiException::notFound);
        checkVersion(room.getVersion(), version, Room.class, id);
        room.update(name, roomType, active);
        return rooms.saveAndFlush(room);
    }

    @Transactional(readOnly = true)
    List<Device> devices() {
        return devices.findAllByOrderByName();
    }

    Device createDevice(String name, String deviceType, Long homeRoomId) {
        checkRoomExists(homeRoomId);
        return devices.saveAndFlush(new Device(name, deviceType, homeRoomId));
    }

    Device updateDevice(long id, String name, String deviceType, Long homeRoomId, boolean active, long version) {
        checkRoomExists(homeRoomId);
        Device device = devices.findById(id).orElseThrow(ApiException::notFound);
        checkVersion(device.getVersion(), version, Device.class, id);
        device.update(name, deviceType, homeRoomId, active);
        return devices.saveAndFlush(device);
    }

    private static void check(Treatment.Details details) {
        if (details.consultation() && details.requiresPriorConsultation()) {
            throw ApiException.invalidField("requiresPriorConsultation", "validation.consultation");
        }
    }

    private void checkRoomExists(Long roomId) {
        if (roomId != null && !rooms.existsById(roomId)) {
            throw ApiException.notFound();
        }
    }

    private static void checkVersion(long current, long expected, Class<?> type, long id) {
        if (current != expected) {
            throw new ObjectOptimisticLockingFailureException(type, id);
        }
    }
}
