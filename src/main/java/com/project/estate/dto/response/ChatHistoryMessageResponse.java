package com.project.estate.dto.response;

import lombok.Builder;

@Builder
public record ChatHistoryMessageResponse(String role, String content) {}
