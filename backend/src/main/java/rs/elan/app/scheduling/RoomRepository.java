package rs.elan.app.scheduling;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface RoomRepository extends JpaRepository<Room, Long> {

    List<Room> findAllByOrderByName();

    List<Room> findAllByActiveTrueAndRoomTypeOrderByName(String roomType);
}
