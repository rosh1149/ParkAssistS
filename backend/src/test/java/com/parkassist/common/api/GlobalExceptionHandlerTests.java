package com.parkassist.common.api;

import com.parkassist.auth.dto.RegisterFacilityAdminRequest;
import com.parkassist.facility.entity.FacilityType;
import jakarta.validation.Valid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTests {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ValidationProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void validationErrorsReturnSafeFieldDetailsWithoutRejectedValues() throws Exception {
        String invalidRequest = """
                {
                  "facilityName":"Test Facility",
                  "facilityType":"PRIVATE",
                  "address":"123 Main Street",
                  "holdTimeoutSeconds":120,
                  "adminName":"Owner",
                  "username":"invalid username",
                  "password":"PasswordWithoutDigits"
                }
                """;

        var response = mockMvc.perform(post("/validation-probe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.details[*].field").value(containsInAnyOrder("password", "username")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertFalse(response.contains("invalid username"));
        assertFalse(response.contains("PasswordWithoutDigits"));
    }

    @RestController
    static class ValidationProbeController {

        @PostMapping("/validation-probe")
        void validate(@Valid @RequestBody RegisterFacilityAdminRequest request) {
        }
    }
}
