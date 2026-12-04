package com.project.estate.dto.ai;

import java.util.List;
import lombok.Builder;

@Builder
public record AiSemanticSearchResponse(
    String query, int totalMatches, List<SemanticPropertyHit> hits) {}
