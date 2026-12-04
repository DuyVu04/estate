package com.project.estate.service.ai;

import com.project.estate.common.response.PageResponse;
import com.project.estate.config.ai.AiProperties;
import com.project.estate.dto.ai.AiPropertySearchResponse;
import com.project.estate.dto.ai.AiSemanticSearchResponse;
import com.project.estate.dto.ai.PropertySearchCriteria;
import com.project.estate.dto.ai.SemanticPropertyHit;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.entity.Property;
import com.project.estate.enums.ErrorCode;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import com.project.estate.exception.AppException;
import com.project.estate.mapper.PropertyMapper;
import com.project.estate.repository.PropertyRepository;
import com.project.estate.repository.spec.PropertySpecifications;
import com.project.estate.service.PropertyService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

@Slf4j
@Service
public class PropertySearchAiService {

  private static final int MAX_SEMANTIC_TOP_K = 20;

  private final ChatClient extractionChatClient;
  private final PropertyService propertyService;
  @Nullable private final VectorStore vectorStore;
  @Nullable private final PropertyRepository propertyRepository;
  @Nullable private final PropertyMapper propertyMapper;
  private final double defaultSimilarityThreshold;

  public PropertySearchAiService(ChatClient extractionChatClient, PropertyService propertyService) {
    this(extractionChatClient, propertyService, null, null, null, null);
  }

  @Autowired
  public PropertySearchAiService(
      @Qualifier("extractionChatClient") ChatClient extractionChatClient,
      PropertyService propertyService,
      @Nullable VectorStore vectorStore,
      @Nullable PropertyRepository propertyRepository,
      @Nullable PropertyMapper propertyMapper,
      @Nullable AiProperties aiProperties) {
    this.extractionChatClient = extractionChatClient;
    this.propertyService = propertyService;
    this.vectorStore = vectorStore;
    this.propertyRepository = propertyRepository;
    this.propertyMapper = propertyMapper;
    this.defaultSimilarityThreshold =
        aiProperties != null ? aiProperties.rag().similarityThreshold() : 0.5;
  }

  @Transactional(readOnly = true)
  public AiPropertySearchResponse searchByNaturalLanguage(String query, Pageable pageable) {
    String trimmedQuery = query.trim();
    PropertySearchCriteria criteria = extractCriteria(trimmedQuery);
    log.info("[AI_SMART_SEARCH] query='{}' -> extractedCriteria={}", trimmedQuery, criteria);

    Specification<Property> spec = PropertySpecifications.fromCriteria(criteria);
    Page<PropertyResponse> page = propertyService.search(spec, pageable);

    return AiPropertySearchResponse.builder()
        .originalQuery(trimmedQuery)
        .extractedCriteria(criteria)
        .properties(PageResponse.of(page))
        .build();
  }

  @Transactional(readOnly = true)
  public AiSemanticSearchResponse semanticSearch(
      String query,
      @Nullable String district,
      @Nullable PropertyType propertyType,
      @Nullable BigDecimal maxPrice,
      int topK) {
    if (vectorStore == null || propertyRepository == null || propertyMapper == null) {
      throw new AppException(ErrorCode.AI_SERVICE_UNAVAILABLE);
    }

    String trimmedQuery = query.trim();
    int safeTopK = Math.clamp(topK, 1, MAX_SEMANTIC_TOP_K);

    FilterExpressionBuilder b = new FilterExpressionBuilder();
    FilterExpressionBuilder.Op filterOp =
        b.and(
            b.eq(
                PropertyDocumentMapper.SOURCE_TYPE_KEY,
                PropertyDocumentMapper.SOURCE_TYPE_PROPERTY),
            b.eq("status", PropertyStatus.AVAILABLE.name()));

    if (district != null && !district.isBlank()) {
      filterOp = b.and(filterOp, b.eq("district", district.trim()));
    }
    if (propertyType != null) {
      filterOp = b.and(filterOp, b.eq("property_type", propertyType.name()));
    }
    if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) > 0) {
      filterOp = b.and(filterOp, b.lte("price", maxPrice.doubleValue()));
    }

    SearchRequest searchRequest =
        SearchRequest.builder()
            .query(trimmedQuery)
            .topK(safeTopK)
            .similarityThreshold(defaultSimilarityThreshold)
            .filterExpression(filterOp.build())
            .build();

    List<Document> matchedDocs = vectorStore.similaritySearch(searchRequest);
    if (matchedDocs == null || matchedDocs.isEmpty()) {
      return AiSemanticSearchResponse.builder()
          .query(trimmedQuery)
          .totalMatches(0)
          .hits(List.of())
          .build();
    }

    List<String> orderedIds =
        matchedDocs.stream()
            .map(d -> d.getMetadata().get(PropertyDocumentMapper.PROPERTY_ID_KEY))
            .filter(Objects::nonNull)
            .map(Object::toString)
            .distinct()
            .toList();

    Map<String, Property> propertyById =
        propertyRepository.findAllById(orderedIds).stream()
            .filter(p -> PropertyStatus.AVAILABLE.equals(p.getStatus()))
            .collect(Collectors.toMap(Property::getId, Function.identity()));

    List<SemanticPropertyHit> hits = new ArrayList<>();
    for (Document doc : matchedDocs) {
      Object rawId = doc.getMetadata().get(PropertyDocumentMapper.PROPERTY_ID_KEY);
      if (rawId == null) {
        continue;
      }
      Property entity = propertyById.get(rawId.toString());
      if (entity != null) {
        hits.add(
            SemanticPropertyHit.builder()
                .property(propertyMapper.toPropertyResponse(entity))
                .similarityScore(doc.getScore())
                .build());
      }
    }

    log.info(
        "[AI_SEMANTIC_SEARCH] query='{}' -> {} vector match(es), {} hydrated AVAILABLE listing(s)",
        trimmedQuery,
        matchedDocs.size(),
        hits.size());

    return AiSemanticSearchResponse.builder()
        .query(trimmedQuery)
        .totalMatches(hits.size())
        .hits(hits)
        .build();
  }

  public PropertySearchCriteria extractCriteria(String query) {
    try {
      PropertySearchCriteria raw =
          extractionChatClient
              .prompt()
              .user(query.trim())
              .call()
              .entity(PropertySearchCriteria.class);
      if (raw == null) {
        throw new AppException(ErrorCode.AI_INVALID_RESPONSE);
      }
      return raw.normalized();
    } catch (AppException
        | TransientAiException
        | NonTransientAiException
        | ResourceAccessException ex) {
      throw ex;
    } catch (RuntimeException ex) {
      log.warn(
          "[AI_EXTRACTION_FAILED] Failed to parse structured criteria for query='{}': {}",
          query,
          ex.getMessage());
      throw new AppException(ErrorCode.AI_INVALID_RESPONSE);
    }
  }
}
