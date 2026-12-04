package com.project.estate.service.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.dto.ai.AiPropertySearchResponse;
import com.project.estate.dto.ai.PropertySearchCriteria;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.entity.Property;
import com.project.estate.enums.ErrorCode;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import com.project.estate.exception.AppException;
import com.project.estate.service.PropertyService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class PropertySearchAiServiceTest {

  static class StubExtractionChatModel implements ChatModel {
    String jsonToReturn;
    RuntimeException exceptionToThrow;

    @Override
    public org.springframework.ai.chat.model.ChatResponse call(Prompt prompt) {
      if (exceptionToThrow != null) {
        throw exceptionToThrow;
      }
      return new org.springframework.ai.chat.model.ChatResponse(
          List.of(new Generation(new AssistantMessage(jsonToReturn))));
    }
  }

  static class StubPropertyService extends PropertyService {
    Specification<Property> capturedSpec;
    Page<PropertyResponse> pageToReturn = Page.empty();

    StubPropertyService() {
      super(null, null, null);
    }

    @Override
    public Page<PropertyResponse> search(Specification<Property> specification, Pageable pageable) {
      this.capturedSpec = specification;
      return pageToReturn;
    }
  }

  private PropertySearchAiService createService(
      StubExtractionChatModel chatModel, StubPropertyService propertyService) {
    ChatClient extractionClient = ChatClient.builder(chatModel).build();
    return new PropertySearchAiService(extractionClient, propertyService);
  }

  @Test
  @DisplayName(
      "Should parse Vietnamese query into structured PropertySearchCriteria and query PropertyService")
  void searchByNaturalLanguage_ExtractsCriteriaAndReturnsProperties() {
    StubExtractionChatModel chatModel = new StubExtractionChatModel();
    chatModel.jsonToReturn =
        """
        {
          "district": "Quận 2",
          "city": "Hồ Chí Minh",
          "propertyType": "APARTMENT",
          "minPrice": null,
          "maxPrice": 5000000000,
          "minBedrooms": 2,
          "minArea": 70
        }
        """;

    StubPropertyService propertyService = new StubPropertyService();
    PropertyResponse sampleProperty =
        PropertyResponse.builder()
            .id("prop-001")
            .title("Căn hộ Thảo Điền 2PN")
            .district("Quận 2")
            .city("Hồ Chí Minh")
            .propertyType(PropertyType.APARTMENT)
            .price(new BigDecimal("4500000000"))
            .bedrooms(2)
            .area(new BigDecimal("75"))
            .status(PropertyStatus.AVAILABLE)
            .build();
    propertyService.pageToReturn =
        new PageImpl<>(List.of(sampleProperty), PageRequest.of(0, 10), 1);

    PropertySearchAiService service = createService(chatModel, propertyService);

    AiPropertySearchResponse response =
        service.searchByNaturalLanguage(
            "Tìm căn hộ ở Quận 2, TP.HCM, 2PN, trên 70m2, dưới 5 tỷ", PageRequest.of(0, 10));

    PropertySearchCriteria criteria = response.extractedCriteria();
    assertEquals("Quận 2", criteria.district());
    assertEquals("Hồ Chí Minh", criteria.city());
    assertEquals(PropertyType.APARTMENT, criteria.propertyType());
    assertNull(criteria.minPrice());
    assertEquals(new BigDecimal("5000000000"), criteria.maxPrice());
    assertEquals(2, criteria.minBedrooms());
    assertEquals(new BigDecimal("70"), criteria.minArea());

    assertNotNull(propertyService.capturedSpec);
    assertEquals(1, response.properties().items().size());
    assertEquals("prop-001", response.properties().items().get(0).id());
  }

  @Test
  @DisplayName(
      "Should sanitize invalid LLM bounds: swap minPrice > maxPrice, drop negative values and 'null' strings")
  void extractCriteria_NormalizesInvertedPricesAndInvalidValues() {
    StubExtractionChatModel chatModel = new StubExtractionChatModel();
    chatModel.jsonToReturn =
        """
        {
          "district": " null ",
          "city": "   ",
          "propertyType": "VILLA",
          "minPrice": 15000000000,
          "maxPrice": 10000000000,
          "minBedrooms": -2,
          "minArea": 0
        }
        """;

    PropertySearchAiService service = createService(chatModel, new StubPropertyService());
    PropertySearchCriteria criteria = service.extractCriteria("Villa từ 10 đến 15 tỷ");

    assertNull(criteria.district());
    assertNull(criteria.city());
    assertEquals(PropertyType.VILLA, criteria.propertyType());
    assertEquals(new BigDecimal("10000000000"), criteria.minPrice());
    assertEquals(new BigDecimal("15000000000"), criteria.maxPrice());
    assertNull(criteria.minBedrooms());
    assertNull(criteria.minArea());
  }

  @Test
  @DisplayName(
      "Should map malformed JSON output to AppException(AI_INVALID_RESPONSE) while preserving TransientAiException")
  void extractCriteria_HandlesInvalidJsonAndPreservesUpstreamExceptions() {
    StubExtractionChatModel chatModel = new StubExtractionChatModel();
    chatModel.jsonToReturn = "Sorry, I cannot output JSON right now!";
    PropertySearchAiService service = createService(chatModel, new StubPropertyService());

    AppException ex = assertThrows(AppException.class, () -> service.extractCriteria("Tìm nhà"));
    assertEquals(ErrorCode.AI_INVALID_RESPONSE, ex.getErrorCode());

    chatModel.exceptionToThrow = new TransientAiException("Tunnel timeout");
    assertThrows(TransientAiException.class, () -> service.extractCriteria("Tìm nhà"));
  }
}
