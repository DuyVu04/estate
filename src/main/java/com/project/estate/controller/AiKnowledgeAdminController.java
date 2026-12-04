package com.project.estate.controller;

import com.project.estate.common.response.ApiResponse;
import com.project.estate.dto.ai.ReindexResponse;
import com.project.estate.service.ai.KnowledgeIngestionService;
import com.project.estate.service.ai.PropertyIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/ai/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(
    name = "AI Knowledge Admin",
    description =
        "Admin endpoints for reindexing property embeddings and policy documents in pgvector")
public class AiKnowledgeAdminController {

  private final PropertyIngestionService propertyIngestionService;
  private final KnowledgeIngestionService knowledgeIngestionService;

  @PostMapping("/reindex/properties")
  @Operation(
      summary = "Reindex all active properties into pgvector",
      description = "Rebuilds vector embeddings for all AVAILABLE and RESERVED properties.")
  public ApiResponse<ReindexResponse> reindexProperties() {
    int count = propertyIngestionService.reindexAllProperties();
    return ApiResponse.success(
        ReindexResponse.builder().target("properties").indexedCount(count).build());
  }

  @PostMapping("/reindex/knowledge")
  @Operation(
      summary = "Reindex policy & legal markdown documents into pgvector",
      description = "Reads, splits, and embeds all classpath knowledge/*.md documents.")
  public ApiResponse<ReindexResponse> reindexKnowledge() {
    int count = knowledgeIngestionService.reindexAllKnowledge();
    return ApiResponse.success(
        ReindexResponse.builder().target("knowledge").indexedCount(count).build());
  }
}
