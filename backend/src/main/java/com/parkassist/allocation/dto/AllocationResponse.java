package com.parkassist.allocation.dto;

import java.util.List;

public record AllocationResponse(AllocationCandidate recommendation, List<AllocationCandidate> alternatives, String message) {
}
