package com.agencecolis.logistics.web;

import com.agencecolis.logistics.service.RequestContestService;
import com.agencecolis.logistics.service.RequestService;
import com.agencecolis.logistics.web.dto.ContestRefusalResponse;
import com.agencecolis.logistics.service.RequestService.RequestPhotoView;
import com.agencecolis.logistics.service.ShipmentService;
import com.agencecolis.logistics.service.TripService;
import com.agencecolis.logistics.web.dto.RequestResponse;
import com.agencecolis.logistics.web.dto.ShipmentResponse;
import com.agencecolis.logistics.web.dto.ShipmentSummaryResponse;
import com.agencecolis.logistics.web.dto.TripResponse;
import com.agencecolis.platform.identity.Role;
import com.agencecolis.platform.security.JwtPrincipal;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class LogisticsController {

    private final TripService tripService;
    private final RequestService requestService;
    private final RequestContestService requestContestService;
    private final ShipmentService shipmentService;

    @GetMapping("/api/trips")
    List<TripResponse> mine() {
        return tripService.listMine(SecuritySupport.requireUser());
    }

    @GetMapping("/api/trips/{id}")
    TripResponse trip(@PathVariable UUID id) {
        return tripService.getMine(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/trips")
    TripResponse createTrip(@Valid @RequestBody CreateTripRequest request) {
        return tripService.create(
                SecuritySupport.requireUser(),
                request.departureCity(),
                request.destinationCity(),
                request.flightDate(),
                request.pricePerKgCents(),
                request.totalKg(),
                request.depositAddress(),
                request.parcelTypes()
        );
    }

    @PatchMapping("/api/trips/{id}")
    TripResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateTripRequest request) {
        return tripService.update(
                SecuritySupport.requireUser(),
                id,
                request.departureCity(),
                request.destinationCity(),
                request.flightDate(),
                request.pricePerKgCents(),
                request.totalKg(),
                request.depositAddress(),
                request.parcelTypes()
        );
    }

    @PostMapping("/api/trips/{id}/publish")
    TripResponse publish(@PathVariable UUID id) {
        return tripService.publish(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/trips/{id}/pause")
    TripResponse pause(@PathVariable UUID id) {
        return tripService.pause(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/trips/{id}/close")
    TripResponse close(@PathVariable UUID id) {
        return tripService.close(SecuritySupport.requireUser(), id);
    }

    @DeleteMapping("/api/trips/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTrip(@PathVariable UUID id) {
        tripService.delete(SecuritySupport.requireUser(), id);
    }

    @GetMapping("/api/feed/trips")
    List<TripResponse> feed(
            @RequestParam(required = false) String departureCity,
            @RequestParam(required = false) String destinationCity,
            @RequestParam(required = false) Long maxPricePerKgCents,
            @RequestParam(defaultValue = "false") boolean verifiedOnly
    ) {
        UUID shipperViewerId = SecuritySupport.currentUser()
                .filter(principal -> principal.role() == Role.SHIPPER)
                .map(JwtPrincipal::id)
                .orElse(null);
        return tripService.feed(departureCity, destinationCity, maxPricePerKgCents, verifiedOnly, shipperViewerId);
    }

    @GetMapping("/api/requests")
    List<RequestResponse> listRequests() {
        return requestService.list(SecuritySupport.requireUser());
    }

    @GetMapping("/api/requests/{id}")
    RequestResponse request(@PathVariable UUID id) {
        return requestService.get(SecuritySupport.requireUser(), id);
    }

    @GetMapping("/api/requests/{id}/photos")
    List<RequestPhotoView> requestPhotos(@PathVariable UUID id) {
        return requestService.photos(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/requests")
    RequestResponse createRequest(@Valid @RequestBody CreateRequest request) {
        return requestService.create(
                SecuritySupport.requireUser(),
                request.tripId(),
                request.content(),
                request.weightKg(),
                request.note(),
                request.photoKeys()
        );
    }

    @PatchMapping("/api/requests/{id}")
    RequestResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        return requestService.update(
                SecuritySupport.requireUser(),
                id,
                request.content(),
                request.weightKg(),
                request.note()
        );
    }

    @PostMapping("/api/requests/{id}/confirm-weight")
    RequestResponse confirmWeight(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request) {
        return requestService.confirmWeight(
                SecuritySupport.requireUser(),
                id,
                request.content(),
                request.weightKg(),
                request.note()
        );
    }

    @PostMapping("/api/requests/{id}/accept")
    RequestResponse accept(@PathVariable UUID id) {
        return requestService.accept(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/requests/{id}/refuse")
    RequestResponse refuse(@PathVariable UUID id, @Valid @RequestBody RefuseRequest request) {
        return requestService.refuse(SecuritySupport.requireUser(), id, request.reason());
    }

    @PostMapping("/api/requests/{id}/contest-refusal")
    ContestRefusalResponse contestRefusal(@PathVariable UUID id, @Valid @RequestBody ContestRefusalRequest request) {
        return requestContestService.contest(SecuritySupport.requireUser(), id, request.explanation());
    }

    @GetMapping("/api/shipments")
    List<ShipmentSummaryResponse> shipments(@org.springframework.web.bind.annotation.RequestParam(required = false) String ref) {
        JwtPrincipal user = SecuritySupport.requireUser();
        if (user.role() == Role.SHIPPER) {
            return shipmentService.listForShipper(user, ref);
        }
        return shipmentService.listPaidForProvider(user, ref);
    }

    @GetMapping("/api/shipments/{id}")
    ShipmentResponse shipment(@PathVariable UUID id) {
        return shipmentService.get(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/shipments/{id}/steps")
    ShipmentResponse advance(@PathVariable UUID id) {
        return shipmentService.advance(SecuritySupport.requireUser(), id);
    }

    @PostMapping("/api/trips/code/{tripCode}/steps")
    List<ShipmentResponse> advanceTrip(@PathVariable UUID tripCode) {
        return shipmentService.advanceByTripCode(SecuritySupport.requireUser(), tripCode);
    }

    public record UpdateTripRequest(
            @NotBlank String departureCity,
            @NotBlank String destinationCity,
            @NotNull LocalDate flightDate,
            @Positive long pricePerKgCents,
            @Positive double totalKg,
            @NotBlank @Size(max = 240) String depositAddress,
            @NotEmpty List<@NotBlank @Size(max = 80) String> parcelTypes
    ) {
    }

    public record CreateTripRequest(
            @NotBlank String departureCity,
            @NotBlank String destinationCity,
            @NotNull LocalDate flightDate,
            @Positive long pricePerKgCents,
            @Positive double totalKg,
            @NotBlank String depositAddress,
            List<@NotBlank String> parcelTypes
    ) {
    }

    public record CreateRequest(
            @NotNull UUID tripId,
            @NotBlank @Size(min = 2, max = 120) String content,
            @Positive double weightKg,
            @Size(max = 300) String note,
            List<String> photoKeys
    ) {
    }

    public record RefuseRequest(@NotBlank @Size(max = 300) String reason) {
    }

    public record ContestRefusalRequest(@NotBlank @Size(min = 10, max = 2000) String explanation) {
    }

    public record UpdateRequest(
            @NotBlank @Size(min = 2, max = 120) String content,
            @DecimalMin("0.01") @DecimalMax("9999.99") double weightKg,
            @Size(max = 300) String note
    ) {
    }
}
