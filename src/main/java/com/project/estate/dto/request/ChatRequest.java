package com.project.estate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
    @NotBlank(message = "Message must not be blank") String message,
    @Size(max = 36, message = "Conversation ID must be at most 36 characters")
        String conversationId) {}
