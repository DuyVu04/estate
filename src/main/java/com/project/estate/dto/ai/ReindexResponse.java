package com.project.estate.dto.ai;

import lombok.Builder;

@Builder
public record ReindexResponse(String target, int indexedCount) {}
