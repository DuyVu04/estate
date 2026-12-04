package com.project.estate.dto.ai;

import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import java.math.BigDecimal;
import lombok.Builder;

@Builder
public record PropertyDetailToolResult(
    boolean found,
    String message,
    String id,
    String title,
    String description,
    PropertyType propertyType,
    String address,
    String ward,
    String district,
    String city,
    BigDecimal priceVnd,
    BigDecimal areaM2,
    Integer bedrooms,
    Integer bathrooms,
    PropertyStatus status) {}
