package com.project.estate.controller;

import com.project.estate.common.response.ApiResponse;
import com.project.estate.dto.ai.AiPropertySearchRequest;
import com.project.estate.dto.ai.AiPropertySearchResponse;
import com.project.estate.dto.ai.AiSemanticSearchResponse;
import com.project.estate.enums.PropertyType;
import com.project.estate.service.ai.PropertySearchAiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/v1/ai/properties")
@RequiredArgsConstructor
@Tag(
    name = "AI Property Search",
    description =
        "Natural language Structured Output search and pgvector Semantic Similarity search for real estate listings")
public class AiPropertySearchController {

  private final PropertySearchAiService propertySearchAiService;

  @PostMapping("/search")
  @Operation(
      summary = "Smart property search (POST)",
      description =
          "Extracts structured filters (district, city, type, price, bedrooms, area) from natural language and queries available properties in PostgreSQL.")
  public ApiResponse<AiPropertySearchResponse> searchPost(
      @RequestBody @Valid AiPropertySearchRequest request, Pageable pageable) {
    return ApiResponse.success(
        propertySearchAiService.searchByNaturalLanguage(request.query(), pageable));
  }

  @GetMapping("/search")
  @Operation(
      summary = "Smart property search (GET)",
      description =
          "Quick query-param endpoint for natural language property search with pagination.")
  public ApiResponse<AiPropertySearchResponse> searchGet(
      @RequestParam
          @NotBlank(message = "Search query must not be blank")
          @Size(max = 500, message = "Search query must be at most 500 characters")
          String query,
      Pageable pageable) {
    return ApiResponse.success(propertySearchAiService.searchByNaturalLanguage(query, pageable));
  }

  @GetMapping("/semantic-search")
  @Operation(
      summary = "Semantic property search via pgvector",
      description =
          "Searches property embeddings by lifestyle/vibe description (e.g. 'yên tĩnh gần sông cho gia đình đa thế hệ') combined with optional metadata filters.")
  public ApiResponse<AiSemanticSearchResponse> semanticSearch(
      @RequestParam("q")
          @NotBlank(message = "Search query must not be blank")
          @Size(max = 500, message = "Search query must be at most 500 characters")
          String query,
      @RequestParam(required = false) String district,
      @RequestParam(required = false) PropertyType propertyType,
      @RequestParam(required = false) BigDecimal maxPrice,
      @RequestParam(defaultValue = "6") @Min(1) @Max(20) int topK) {
    return ApiResponse.success(
        propertySearchAiService.semanticSearch(query, district, propertyType, maxPrice, topK));
  }
}
