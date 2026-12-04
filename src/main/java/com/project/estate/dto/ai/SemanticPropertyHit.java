package com.project.estate.dto.ai;

import com.project.estate.dto.response.PropertyResponse;
import lombok.Builder;

@Builder
public record SemanticPropertyHit(PropertyResponse property, Double similarityScore) {}
