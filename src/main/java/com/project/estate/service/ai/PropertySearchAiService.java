package com.project.estate.service.ai;

import com.project.estate.common.response.PageResponse;
import com.project.estate.dto.ai.AiPropertySearchResponse;
import com.project.estate.dto.ai.PropertySearchCriteria;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.entity.Property;
import com.project.estate.enums.ErrorCode;
import com.project.estate.exception.AppException;
import com.project.estate.repository.spec.PropertySpecifications;
import com.project.estate.service.PropertyService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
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

  private final ChatClient extractionChatClient;
  private final PropertyService propertyService;

  public PropertySearchAiService(
      @Qualifier("extractionChatClient") ChatClient extractionChatClient,
      PropertyService propertyService) {
    this.extractionChatClient = extractionChatClient;
    this.propertyService = propertyService;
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
