package com.parkassist.payment.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.payment.dto.AvailablePaymentMethodResponse;
import com.parkassist.payment.dto.PaymentSettingRequest;
import com.parkassist.payment.dto.PaymentSettingResponse;
import com.parkassist.payment.entity.PaymentMethod;
import com.parkassist.payment.service.PaymentSettingsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/payment-settings")
public class PaymentSettingsController {
    private final PaymentSettingsService service;

    public PaymentSettingsController(PaymentSettingsService service) {
        this.service = service;
    }

    /** Full configuration including bank details. Administrators only. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<PaymentSettingResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(AuthenticatedUser.from(jwt).facilityId());
    }

    @PutMapping("/{method}")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentSettingResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable PaymentMethod method,
                                         @Valid @RequestBody PaymentSettingRequest request) {
        AuthenticatedUser user = AuthenticatedUser.from(jwt);
        return service.update(user.facilityId(), user.userId(), method, request);
    }

    /** Enabled methods with customer-facing payment instructions, for the operator consoles. */
    @GetMapping("/available")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF_ENTRY', 'STAFF_EXIT')")
    public List<AvailablePaymentMethodResponse> available(@AuthenticationPrincipal Jwt jwt) {
        return service.available(AuthenticatedUser.from(jwt).facilityId());
    }
}
