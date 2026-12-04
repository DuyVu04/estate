package com.project.estate.dto.ai;

import com.project.estate.common.response.PageResponse;
import com.project.estate.dto.response.PropertyResponse;
import lombok.Builder;

@Builder
public record AiPropertySearchResponse(
    String originalQuery,
    PropertySearchCriteria extractedCriteria,
    PageResponse<PropertyResponse> properties) {}
