package com.project.estate.dto.ai;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.project.estate.enums.PropertyType;
import java.math.BigDecimal;
import lombok.Builder;

@Builder
public record PropertySearchCriteria(
    @JsonPropertyDescription(
            "District name in Vietnamese if mentioned (e.g. 'Quận 2', 'Thủ Đức', 'Bình Thạnh'). Null if not mentioned.")
        String district,
    @JsonPropertyDescription(
            "City or province name if mentioned (e.g. 'Hồ Chí Minh', 'Hà Nội', 'Đà Nẵng'). Null if not mentioned.")
        String city,
    @JsonPropertyDescription(
            "Property category: APARTMENT, HOUSE, VILLA, LAND, or SHOPHOUSE. Null if not mentioned.")
        PropertyType propertyType,
    @JsonPropertyDescription(
            "Minimum budget/price in VND as a plain number (1 tỷ = 1000000000, 500 triệu = 500000000). Null if not mentioned.")
        BigDecimal minPrice,
    @JsonPropertyDescription(
            "Maximum budget/price in VND as a plain number (e.g. 5 tỷ = 5000000000, 4.5 tỷ = 4500000000). Null if not mentioned.")
        BigDecimal maxPrice,
    @JsonPropertyDescription("Minimum number of bedrooms if mentioned. Null if not mentioned.")
        Integer minBedrooms,
    @JsonPropertyDescription(
            "Minimum area in square meters (m2) if mentioned. Null if not mentioned.")
        BigDecimal minArea) {

  /** Post-processes and sanitizes LLM-extracted criteria to guarantee valid query bounds. */
  public PropertySearchCriteria normalized() {
    String cleanDistrict = cleanText(district);
    String cleanCity = cleanText(city);
    BigDecimal cleanMinPrice = positiveOrNull(minPrice);
    BigDecimal cleanMaxPrice = positiveOrNull(maxPrice);
    Integer cleanMinBedrooms = (minBedrooms != null && minBedrooms > 0) ? minBedrooms : null;
    BigDecimal cleanMinArea = positiveOrNull(minArea);

    if (cleanMinPrice != null
        && cleanMaxPrice != null
        && cleanMinPrice.compareTo(cleanMaxPrice) > 0) {
      BigDecimal tmp = cleanMinPrice;
      cleanMinPrice = cleanMaxPrice;
      cleanMaxPrice = tmp;
    }

    return PropertySearchCriteria.builder()
        .district(cleanDistrict)
        .city(cleanCity)
        .propertyType(propertyType)
        .minPrice(cleanMinPrice)
        .maxPrice(cleanMaxPrice)
        .minBedrooms(cleanMinBedrooms)
        .minArea(cleanMinArea)
        .build();
  }

  private static String cleanText(String input) {
    if (input == null) {
      return null;
    }
    String trimmed = input.trim();
    if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) {
      return null;
    }
    return trimmed;
  }

  private static BigDecimal positiveOrNull(BigDecimal value) {
    return (value != null && value.compareTo(BigDecimal.ZERO) > 0) ? value : null;
  }
}
