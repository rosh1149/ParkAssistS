package com.parkassist.platform.controller;

import com.parkassist.platform.dto.PlatformDtos.PublicFacility;
import com.parkassist.platform.service.PublicFacilityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Customer facility discovery (no sign-in). */
@RestController
@RequestMapping("/public/facilities")
public class PublicFacilityController {
    private final PublicFacilityService service;

    public PublicFacilityController(PublicFacilityService service) {
        this.service = service;
    }

    @GetMapping
    public List<PublicFacility> list(@RequestParam(required = false) String q) {
        return service.list(q);
    }
}
