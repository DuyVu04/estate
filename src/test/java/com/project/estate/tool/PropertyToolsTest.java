package com.project.estate.tool;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.dto.ai.PropertyDetailToolResult;
import com.project.estate.dto.ai.PropertyToolSummary;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.entity.Property;
import com.project.estate.enums.ErrorCode;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import com.project.estate.exception.AppException;
import com.project.estate.service.PropertyService;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

class PropertyToolsTest {

  static class StubPropertyService extends PropertyService {
    final Map<String, PropertyResponse> store = new HashMap<>();
    Page<PropertyResponse> searchPage = Page.empty();
    Pageable capturedPageable;

    StubPropertyService() {
      super(null, null, null);
    }

    @Override
    public Page<PropertyResponse> search(Specification<Property> specification, Pageable pageable) {
      this.capturedPageable = pageable;
      return searchPage;
    }

    @Override
    public PropertyResponse getPropertyById(String id) {
      PropertyResponse found = store.get(id);
      if (found == null) {
        throw new AppException(ErrorCode.PROPERTY_NOT_FOUND);
      }
      return found;
    }
  }

  @Test
  @DisplayName(
      "searchProperties tolerates lowercase/unknown enum strings and caps page size at 5 items")
  void searchProperties_ParsesCaseInsensitiveTypeAndCapsResults() {
    StubPropertyService stubService = new StubPropertyService();
    PropertyResponse villa =
        PropertyResponse.builder()
            .id("prop-villa-1")
            .title("Biệt thự Thảo Điền")
            .propertyType(PropertyType.VILLA)
            .district("Quận 2")
            .city("Hồ Chí Minh")
            .price(new BigDecimal("18000000000"))
            .area(new BigDecimal("250"))
            .bedrooms(4)
            .bathrooms(4)
            .status(PropertyStatus.AVAILABLE)
            .build();
    stubService.searchPage = new PageImpl<>(List.of(villa));

    PropertyTools tools = new PropertyTools(stubService);

    List<PropertyToolSummary> summaries =
        tools.searchProperties(
            "Quận 2", "Hồ Chí Minh", "villa", new BigDecimal("20000000000"), 3, null);

    assertEquals(1, summaries.size());
    assertEquals("prop-villa-1", summaries.get(0).id());
    assertEquals(PropertyType.VILLA, summaries.get(0).propertyType());
    assertEquals(5, stubService.capturedPageable.getPageSize());

    // Unknown propertyType string degrades gracefully to null without crashing
    assertDoesNotThrow(
        () -> tools.searchProperties("Quận 2", null, "unknown_type", null, null, null));
  }

  @Test
  @DisplayName(
      "getPropertyDetail and checkPropertyAvailability return found=false for missing or HIDDEN properties")
  void getPropertyDetail_HidesNonPublicAndHandlesMissingProperties() {
    StubPropertyService stubService = new StubPropertyService();
    stubService.store.put(
        "prop-available",
        PropertyResponse.builder()
            .id("prop-available")
            .title("Căn hộ Quận 1")
            .status(PropertyStatus.AVAILABLE)
            .price(new BigDecimal("6000000000"))
            .build());
    stubService.store.put(
        "prop-hidden",
        PropertyResponse.builder()
            .id("prop-hidden")
            .title("Căn hộ nội bộ")
            .status(PropertyStatus.HIDDEN)
            .build());

    PropertyTools tools = new PropertyTools(stubService);

    PropertyDetailToolResult ok = tools.getPropertyDetail("prop-available");
    assertTrue(ok.found());
    assertEquals("Căn hộ Quận 1", ok.title());
    assertTrue(tools.checkPropertyAvailability("prop-available").contains("AVAILABLE"));

    PropertyDetailToolResult hidden = tools.getPropertyDetail("prop-hidden");
    assertFalse(hidden.found());

    PropertyDetailToolResult missing = tools.getPropertyDetail("does-not-exist");
    assertFalse(missing.found());

    PropertyDetailToolResult blank = tools.getPropertyDetail("   ");
    assertFalse(blank.found());
  }
}
