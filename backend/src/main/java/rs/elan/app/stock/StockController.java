package rs.elan.app.stock;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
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

@RestController
@RequestMapping("/api/stock")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPTION', 'NURSE')")
class StockController {

    private static final int MOST = 100_000;

    record StockItemRequest(
            @NotBlank(message = "{validation.required}")
            @Size(max = 100, message = "{validation.too-long}") String name,
            @NotBlank(message = "{validation.required}")
            @Size(max = 20, message = "{validation.too-long}") String unit,
            @NotNull(message = "{validation.required}")
            @Min(value = 0, message = "{validation.quantity-or-zero}")
            @Max(value = MOST, message = "{validation.quantity-or-zero}") Integer minimum) {
    }

    record UpdateStockItemRequest(@NotNull(message = "{validation.required}") @Valid StockItemRequest item,
            @NotNull(message = "{validation.required}") Boolean active,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record DeliveryRequest(
            @NotNull(message = "{validation.required}")
            @Min(value = 1, message = "{validation.quantity}")
            @Max(value = MOST, message = "{validation.quantity}") Integer quantity,
            @Schema(description = "The last day of use; left out when it does not expire") LocalDate expiresOn) {
    }

    record UseStockRequest(
            @NotNull(message = "{validation.required}")
            @Min(value = 1, message = "{validation.quantity}")
            @Max(value = MOST, message = "{validation.quantity}") Integer quantity) {
    }

    record CorrectBatchRequest(
            @NotNull(message = "{validation.required}")
            @Min(value = 0, message = "{validation.quantity-or-zero}")
            @Max(value = MOST, message = "{validation.quantity-or-zero}") Integer quantity,
            LocalDate expiresOn,
            @NotNull(message = "{validation.required}") Long version) {
    }

    record StockBatchResponse(long id, int quantity,
            @Schema(types = {"string", "null"}, format = "date") LocalDate expiresOn,
            StockBatch.Expiry expiry, long version) {
    }

    record StockItemResponse(long id, String name, String unit, int minimum, boolean active,
            @Schema(description = "Without expired deliveries") int usable,
            @Schema(description = "True once the usable quantity has fallen to the minimum") boolean low,
            List<StockBatchResponse> batches, long version) {

        static StockItemResponse of(StockService.Level level) {
            StockItem item = level.item();
            return new StockItemResponse(item.getId(), item.getName(), item.getUnit(), item.getMinimum(),
                    item.isActive(), level.usable(), level.isLow(),
                    level.batches().stream().map(batch -> new StockBatchResponse(batch.getId(), batch.getQuantity(),
                            batch.getExpiresOn(), batch.expiry(level.today()), batch.getVersion())).toList(),
                    item.getVersion());
        }
    }

    private final StockService service;

    StockController(StockService service) {
        this.service = service;
    }

    @GetMapping
    List<StockItemResponse> stock() {
        return service.levels().stream().map(StockItemResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StockItemResponse createStockItem(@Valid @RequestBody StockItemRequest request) {
        return StockItemResponse.of(
                service.create(request.name().strip(), request.unit().strip(), request.minimum()));
    }

    @PutMapping("/{id}")
    StockItemResponse updateStockItem(@PathVariable long id, @Valid @RequestBody UpdateStockItemRequest request) {
        StockItemRequest item = request.item();
        return StockItemResponse.of(service.update(id, item.name().strip(), item.unit().strip(), item.minimum(),
                request.active(), request.version()));
    }

    @PostMapping("/{id}/deliveries")
    StockItemResponse receive(@PathVariable long id, @Valid @RequestBody DeliveryRequest request) {
        return StockItemResponse.of(service.receive(id, request.quantity(), request.expiresOn()));
    }

    @PostMapping("/{id}/use")
    StockItemResponse use(@PathVariable long id, @Valid @RequestBody UseStockRequest request) {
        return StockItemResponse.of(service.use(id, request.quantity()));
    }

    @PutMapping("/deliveries/{id}")
    StockItemResponse correct(@PathVariable long id, @Valid @RequestBody CorrectBatchRequest request) {
        return StockItemResponse.of(
                service.correct(id, request.quantity(), request.expiresOn(), request.version()));
    }
}
