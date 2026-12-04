package com.project.estate.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiPropertySearchRequest(
    @NotBlank(message = "Search query must not be blank")
        @Size(max = 500, message = "Search query must be at most 500 characters")
        String query) {}
