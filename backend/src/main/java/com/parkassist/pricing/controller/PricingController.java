package com.parkassist.pricing.controller;

import com.parkassist.auth.dto.AuthenticatedUser;
import com.parkassist.pricing.dto.PricingRuleRequest;
import com.parkassist.pricing.dto.PricingRuleResponse;
import com.parkassist.pricing.service.PricingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/pricing-rules")
@PreAuthorize("hasRole('ADMIN')")
public class PricingController {

    private final PricingService pricingService;

    public PricingController(PricingService pricingService) {
        this.pricingService = pricingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PricingRuleResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PricingRuleRequest request) {
        return pricingService.create(AuthenticatedUser.from(jwt).facilityId(), request);
    }

    @GetMapping
    public List<PricingRuleResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return pricingService.list(AuthenticatedUser.from(jwt).facilityId());
    }

    @PutMapping("/{ruleId}")
    public PricingRuleResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable java.util.UUID ruleId,
                                      @Valid @RequestBody PricingRuleRequest request) {
        return pricingService.update(AuthenticatedUser.from(jwt).facilityId(), ruleId, request);
    }
}
