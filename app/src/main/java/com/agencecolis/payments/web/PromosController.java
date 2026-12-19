package com.agencecolis.payments.web;

import com.agencecolis.payments.service.PromoService;
import com.agencecolis.payments.web.dto.PromoResponse;
import com.agencecolis.payments.web.dto.PromoWriteRequest;
import com.agencecolis.payments.web.dto.RedeemPromoRequest;
import com.agencecolis.payments.web.dto.RedeemPromoResponse;
import com.agencecolis.platform.error.NotFoundException;
import com.agencecolis.platform.security.SecuritySupport;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class PromosController {

    private final PromoService promoService;

    @GetMapping("/api/promos")
    List<PromoResponse> list() {
        return promoService.list(SecuritySupport.requireUser());
    }

    @PostMapping("/api/promos")
    @ResponseStatus(HttpStatus.CREATED)
    PromoResponse create(@Valid @RequestBody PromoWriteRequest request) {
        return promoService.create(SecuritySupport.requireUser(), request);
    }

    @PutMapping("/api/promos/{code}")
    PromoResponse update(@PathVariable String code, @Valid @RequestBody PromoWriteRequest request) {
        return promoService.update(SecuritySupport.requireUser(), code, request);
    }

    @PostMapping("/api/promos/{code}/active")
    PromoResponse setActive(@PathVariable String code, @RequestParam boolean active) {
        return promoService.setActive(SecuritySupport.requireUser(), code, active);
    }

    @DeleteMapping("/api/promos/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String code) {
        promoService.delete(SecuritySupport.requireUser(), code);
    }

    @GetMapping("/api/billing/promos/redeem")
    RedeemPromoResponse current() {
        return promoService.current(SecuritySupport.requireUser())
                .orElseThrow(() -> new NotFoundException("No promo code applied."));
    }

    @PostMapping("/api/billing/promos/redeem")
    RedeemPromoResponse redeem(@Valid @RequestBody RedeemPromoRequest request) {
        return promoService.redeem(SecuritySupport.requireUser(), request.code());
    }

    @DeleteMapping("/api/billing/promos/redeem")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release() {
        promoService.release(SecuritySupport.requireUser());
    }
}
