package rs.elan.app.scheduling;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import rs.elan.app.staff.Role;
import rs.elan.app.staff.Staff;
import rs.elan.app.staff.StaffDirectory;

/** Invented treatments, rooms, devices and hours for local development, until the clinic sends the real ones. */
@Component
@Profile("dev")
@Order(2)
class DemoCatalog implements ApplicationRunner {

    private final CatalogService catalog;
    private final WorkingTimeService workingTime;
    private final StaffDirectory staff;

    DemoCatalog(CatalogService catalog, WorkingTimeService workingTime, StaffDirectory staff) {
        this.catalog = catalog;
        this.workingTime = workingTime;
        this.staff = staff;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!catalog.treatments().isEmpty()) {
            return;
        }
        catalog.createRoom("Ordinacija 1", "Ordinacija");
        catalog.createRoom("Ordinacija 2", "Ordinacija");
        Room laserRoom = catalog.createRoom("Laser soba", "Laser");
        catalog.createDevice("Demo laser", "Laser", laserRoom.getId());

        Set<Role> doctor = Set.of(Role.DOCTOR);
        catalog.createTreatment(new Treatment.Details("Konsultacija", 30, 5, 5, doctor, "Ordinacija", null, true, false));
        catalog.createTreatment(new Treatment.Details("Tretman usana", 45, 15, 5, doctor, "Ordinacija", null, false,
                true));
        catalog.createTreatment(new Treatment.Details("Nega oko očiju", 30, 10, 5, Set.of(Role.DOCTOR, Role.NURSE),
                "Ordinacija", null, false, false));
        catalog.createTreatment(new Treatment.Details("Laser kože", 60, 20, 5, Set.of(Role.DOCTOR, Role.NURSE),
                "Laser", "Laser", false, true));

        for (Staff person : staff.activeWithAnyRole(Set.of(Role.DOCTOR, Role.NURSE))) {
            List<WorkingHours> week = Stream.of(DayOfWeek.values())
                    .filter(day -> day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY)
                    .map(day -> new WorkingHours(person.getId(), day, LocalTime.of(9, 0), LocalTime.of(17, 0)))
                    .toList();
            workingTime.replaceWorkingHours(person.getId(), week);
        }
    }
}
