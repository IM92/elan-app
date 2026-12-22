package rs.elan.app.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface DeviceRepository extends JpaRepository<Device, Long> {

    List<Device> findAllByOrderByName();

    List<Device> findAllByActiveTrueAndDeviceTypeOrderByName(String deviceType);
}
