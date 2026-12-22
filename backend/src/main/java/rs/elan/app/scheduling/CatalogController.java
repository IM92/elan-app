package rs.elan.app.scheduling;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rs.elan.app.staff.Role;

/** Everyone who is signed in can read the catalogue; only administrators change it. */
@RestController
@RequestMapping("/api")
class CatalogController {

    private static final int DEFAULT_STAFF_BUFFER_MIN = 5;

    record TreatmentDetailsRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String name,
            @Schema(description = "For the website, like the next two; left out while there is no translation")
            @Size(max = 100, message = "{validation.too-long}") String nameEn,
            @Size(max = 100, message = "{validation.too-long}") String nameRu,
            @Size(max = 100, message = "{validation.too-long}") String nameUk,
            @NotNull(message = "{validation.required}")
            @Min(value = 1, message = "{validation.duration}")
            @Max(value = 480, message = "{validation.duration}") Integer durationMin,
            @NotNull(message = "{validation.required}")
            @Min(value = 0, message = "{validation.minutes}")
            @Max(value = 480, message = "{validation.minutes}") Integer bufferMin,
            @Schema(description = "5 when left out")
            @Min(value = 0, message = "{validation.minutes}")
            @Max(value = 480, message = "{validation.minutes}") Integer staffBufferMin,
            @NotEmpty(message = "{validation.roles}") Set<@NotNull Role> performedBy,
            @NotBlank(message = "{validation.required}")
            @Size(max = 50, message = "{validation.too-long}") String roomType,
            @Schema(description = "Left out when no device is needed")
            @Size(max = 50, message = "{validation.too-long}") String deviceType,
            @NotNull(message = "{validation.required}") Boolean consultation,
            @NotNull(message = "{validation.required}") Boolean requiresPriorConsultation) {

        Treatment.Details details() {
            return new Treatment.Details(name.strip(), new Treatment.Translations(
                    blankToNull(nameEn), blankToNull(nameRu), blankToNull(nameUk)), durationMin, bufferMin,
                    staffBufferMin == null ? DEFAULT_STAFF_BUFFER_MIN : staffBufferMin, performedBy,
                    roomType.strip(), blankToNull(deviceType),
                    consultation, requiresPriorConsultation);
        }

        private static String blankToNull(String text) {
            return text == null || text.isBlank() ? null : text.strip();
        }
    }

    record UpdateTreatmentRequest(
            @NotNull(message = "{validation.required}") @Valid TreatmentDetailsRequest treatment,
            @NotNull(message = "{validation.required}") Boolean active,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record TreatmentResponse(long id, String name, @Schema(types = {"string", "null"}) String nameEn,
            @Schema(types = {"string", "null"}) String nameRu, @Schema(types = {"string", "null"}) String nameUk, int durationMin, int bufferMin, int staffBufferMin,
            List<Role> performedBy, String roomType, @Schema(types = {"string", "null"}) String deviceType,
            boolean consultation, boolean requiresPriorConsultation, boolean active, long version) {

        static TreatmentResponse of(Treatment t) {
            return new TreatmentResponse(t.getId(), t.getName(), t.getTranslations().nameEn(),
                    t.getTranslations().nameRu(), t.getTranslations().nameUk(), t.getDurationMin(), t.getBufferMin(),
                    t.getStaffBufferMin(), t.getPerformedBy().stream().sorted().toList(), t.getRoomType(),
                    t.getDeviceType(), t.isConsultation(), t.isRequiresPriorConsultation(), t.isActive(),
                    t.getVersion());
        }
    }

    record CreateRoomRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String name,
            @NotBlank(message = "{validation.required}")
            @Size(max = 50, message = "{validation.too-long}") String roomType) {
    }

    record UpdateRoomRequest(
            @NotNull(message = "{validation.required}") @Valid CreateRoomRequest room,
            @NotNull(message = "{validation.required}") Boolean active,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record RoomResponse(long id, String name, String roomType, boolean active, long version) {

        static RoomResponse of(Room room) {
            return new RoomResponse(room.getId(), room.getName(), room.getRoomType(), room.isActive(),
                    room.getVersion());
        }
    }

    record CreateDeviceRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String name,
            @NotBlank(message = "{validation.required}")
            @Size(max = 50, message = "{validation.too-long}") String deviceType,
            @Schema(description = "The only room the device is used in; left out when it can be moved")
            Long homeRoomId) {
    }

    record UpdateDeviceRequest(
            @NotNull(message = "{validation.required}") @Valid CreateDeviceRequest device,
            @NotNull(message = "{validation.required}") Boolean active,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record DeviceResponse(long id, String name, String deviceType,
            @Schema(types = {"integer", "null"}) Long homeRoomId, boolean active, long version) {

        static DeviceResponse of(Device device) {
            return new DeviceResponse(device.getId(), device.getName(), device.getDeviceType(),
                    device.getHomeRoomId(), device.isActive(), device.getVersion());
        }
    }

    private final CatalogService service;

    CatalogController(CatalogService service) {
        this.service = service;
    }

    @GetMapping("/treatments")
    List<TreatmentResponse> treatments() {
        return service.treatments().stream().map(TreatmentResponse::of).toList();
    }

    @PostMapping("/treatments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    TreatmentResponse createTreatment(@Valid @RequestBody TreatmentDetailsRequest request) {
        return TreatmentResponse.of(service.createTreatment(request.details()));
    }

    @PutMapping("/treatments/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    TreatmentResponse updateTreatment(@PathVariable long id, @Valid @RequestBody UpdateTreatmentRequest request) {
        return TreatmentResponse.of(service.updateTreatment(id, request.treatment().details(), request.active(),
                request.version()));
    }

    @GetMapping("/rooms")
    List<RoomResponse> rooms() {
        return service.rooms().stream().map(RoomResponse::of).toList();
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    RoomResponse createRoom(@Valid @RequestBody CreateRoomRequest request) {
        return RoomResponse.of(service.createRoom(request.name().strip(), request.roomType().strip()));
    }

    @PutMapping("/rooms/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    RoomResponse updateRoom(@PathVariable long id, @Valid @RequestBody UpdateRoomRequest request) {
        return RoomResponse.of(service.updateRoom(id, request.room().name().strip(),
                request.room().roomType().strip(), request.active(), request.version()));
    }

    @GetMapping("/devices")
    List<DeviceResponse> devices() {
        return service.devices().stream().map(DeviceResponse::of).toList();
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    DeviceResponse createDevice(@Valid @RequestBody CreateDeviceRequest request) {
        return DeviceResponse.of(service.createDevice(request.name().strip(), request.deviceType().strip(),
                request.homeRoomId()));
    }

    @PutMapping("/devices/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    DeviceResponse updateDevice(@PathVariable long id, @Valid @RequestBody UpdateDeviceRequest request) {
        return DeviceResponse.of(service.updateDevice(id, request.device().name().strip(),
                request.device().deviceType().strip(), request.device().homeRoomId(), request.active(),
                request.version()));
    }
}
