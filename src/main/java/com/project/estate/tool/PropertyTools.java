package com.project.estate.tool;

import com.project.estate.dto.ai.PropertyDetailToolResult;
import com.project.estate.dto.ai.PropertySearchCriteria;
import com.project.estate.dto.ai.PropertyToolSummary;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import com.project.estate.exception.AppException;
import com.project.estate.repository.spec.PropertySpecifications;
import com.project.estate.service.PropertyService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PropertyTools {

  private static final int MAX_TOOL_RESULTS = 5;
  private static final Set<PropertyStatus> PUBLIC_VISIBLE_STATUSES =
      Set.of(PropertyStatus.AVAILABLE, PropertyStatus.RESERVED, PropertyStatus.SOLD);

  private final PropertyService propertyService;

  @Tool(
      description =
          "Search real estate properties currently available in ThompBui Estates database. "
              + "Use this tool whenever the user asks about available listings, prices, locations, bedrooms, or property types. "
              + "Returns up to 5 matching properties.")
  public List<PropertyToolSummary> searchProperties(
      @ToolParam(
              required = false,
              description = "District name, e.g. 'Quận 2', 'Bình Thạnh'. Omit if any district.")
          String district,
      @ToolParam(
              required = false,
              description = "City name, e.g. 'Hồ Chí Minh', 'Hà Nội'. Omit if any city.")
          String city,
      @ToolParam(
              required = false,
              description =
                  "One of APARTMENT, HOUSE, VILLA, LAND, SHOPHOUSE. Omit if any property type.")
          String propertyType,
      @ToolParam(
              required = false,
              description =
                  "Maximum budget in VND (e.g. 5 tỷ = 5000000000). Omit if no upper limit.")
          BigDecimal maxPriceVnd,
      @ToolParam(required = false, description = "Minimum number of bedrooms. Omit if any.")
          Integer minBedrooms,
      @ToolParam(required = false, description = "Minimum area in m2. Omit if any.")
          BigDecimal minAreaM2) {

    PropertyType parsedType = parsePropertyType(propertyType);
    PropertySearchCriteria criteria =
        PropertySearchCriteria.builder()
            .district(district)
            .city(city)
            .propertyType(parsedType)
            .maxPrice(maxPriceVnd)
            .minBedrooms(minBedrooms)
            .minArea(minAreaM2)
            .build()
            .normalized();

    Page<PropertyResponse> page =
        propertyService.search(
            PropertySpecifications.fromCriteria(criteria),
            PageRequest.of(0, MAX_TOOL_RESULTS, Sort.by(Sort.Direction.DESC, "createdAt")));

    List<PropertyToolSummary> results = page.getContent().stream().map(this::toSummary).toList();
    log.info(
        "[AI_TOOL] searchProperties(criteria={}) -> returned {} item(s)", criteria, results.size());
    return results;
  }

  @Tool(
      description =
          "Get full details of a specific property in ThompBui Estates by its exact property ID.")
  public PropertyDetailToolResult getPropertyDetail(
      @ToolParam(description = "Exact property ID (UUID)") String propertyId) {
    if (propertyId == null || propertyId.isBlank()) {
      return PropertyDetailToolResult.builder()
          .found(false)
          .message("Property ID is required")
          .build();
    }
    try {
      PropertyResponse p = propertyService.getPropertyById(propertyId.trim());
      if (p.status() == null || !PUBLIC_VISIBLE_STATUSES.contains(p.status())) {
        return PropertyDetailToolResult.builder()
            .found(false)
            .message("Property not found or not publicly available")
            .build();
      }
      log.info("[AI_TOOL] getPropertyDetail(id={}) -> found title='{}'", propertyId, p.title());
      return PropertyDetailToolResult.builder()
          .found(true)
          .message("OK")
          .id(p.id())
          .title(p.title())
          .description(p.description())
          .propertyType(p.propertyType())
          .address(p.address())
          .ward(p.ward())
          .district(p.district())
          .city(p.city())
          .priceVnd(p.price())
          .areaM2(p.area())
          .bedrooms(p.bedrooms())
          .bathrooms(p.bathrooms())
          .status(p.status())
          .build();
    } catch (AppException ex) {
      log.info("[AI_TOOL] getPropertyDetail(id={}) -> not found", propertyId);
      return PropertyDetailToolResult.builder()
          .found(false)
          .message("Property not found for ID: " + propertyId.trim())
          .build();
    }
  }

  @Tool(
      description =
          "Check whether a specific property is currently AVAILABLE, RESERVED, or SOLD by its exact property ID.")
  public String checkPropertyAvailability(
      @ToolParam(description = "Exact property ID (UUID)") String propertyId) {
    PropertyDetailToolResult detail = getPropertyDetail(propertyId);
    if (!detail.found()) {
      return "Property not found for ID: " + propertyId;
    }
    log.info(
        "[AI_TOOL] checkPropertyAvailability(id={}) -> status={}", propertyId, detail.status());
    return String.format(
        "Property '%s' (ID: %s) currently has status: %s (Price: %s VND)",
        detail.title(), detail.id(), detail.status(), detail.priceVnd());
  }

  private PropertyToolSummary toSummary(PropertyResponse p) {
    return PropertyToolSummary.builder()
        .id(p.id())
        .title(p.title())
        .propertyType(p.propertyType())
        .district(p.district())
        .city(p.city())
        .priceVnd(p.price())
        .areaM2(p.area())
        .bedrooms(p.bedrooms())
        .bathrooms(p.bathrooms())
        .status(p.status())
        .build();
  }

  private static PropertyType parsePropertyType(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return PropertyType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }
}
