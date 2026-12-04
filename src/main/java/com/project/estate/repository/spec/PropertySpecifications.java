package com.project.estate.repository.spec;

import com.project.estate.dto.ai.PropertySearchCriteria;
import com.project.estate.entity.Property;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class PropertySpecifications {

  private PropertySpecifications() {}

  public static Specification<Property> fromCriteria(PropertySearchCriteria criteria) {
    List<Specification<Property>> specs = new ArrayList<>();
    // Public AI search strictly returns AVAILABLE properties
    specs.add(hasStatus(PropertyStatus.AVAILABLE));

    if (criteria == null) {
      return Specification.allOf(specs);
    }

    if (criteria.district() != null && !criteria.district().isBlank()) {
      specs.add(districtContains(criteria.district()));
    }
    if (criteria.city() != null && !criteria.city().isBlank()) {
      specs.add(cityContains(criteria.city()));
    }
    if (criteria.propertyType() != null) {
      specs.add(hasPropertyType(criteria.propertyType()));
    }
    if (criteria.minPrice() != null) {
      specs.add(priceGreaterThanOrEqual(criteria.minPrice()));
    }
    if (criteria.maxPrice() != null) {
      specs.add(priceLessThanOrEqual(criteria.maxPrice()));
    }
    if (criteria.minBedrooms() != null) {
      specs.add(bedroomsGreaterThanOrEqual(criteria.minBedrooms()));
    }
    if (criteria.minArea() != null) {
      specs.add(areaGreaterThanOrEqual(criteria.minArea()));
    }

    return Specification.allOf(specs);
  }

  public static Specification<Property> hasStatus(PropertyStatus status) {
    return (root, query, cb) -> cb.equal(root.get("status"), status);
  }

  public static Specification<Property> districtContains(String district) {
    String pattern = "%" + district.trim().toLowerCase(Locale.ROOT) + "%";
    return (root, query, cb) -> cb.like(cb.lower(root.get("district")), pattern);
  }

  public static Specification<Property> cityContains(String city) {
    String pattern = "%" + city.trim().toLowerCase(Locale.ROOT) + "%";
    return (root, query, cb) -> cb.like(cb.lower(root.get("city")), pattern);
  }

  public static Specification<Property> hasPropertyType(PropertyType propertyType) {
    return (root, query, cb) -> cb.equal(root.get("propertyType"), propertyType);
  }

  public static Specification<Property> priceGreaterThanOrEqual(BigDecimal minPrice) {
    return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("price"), minPrice);
  }

  public static Specification<Property> priceLessThanOrEqual(BigDecimal maxPrice) {
    return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("price"), maxPrice);
  }

  public static Specification<Property> bedroomsGreaterThanOrEqual(Integer minBedrooms) {
    return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("bedrooms"), minBedrooms);
  }

  public static Specification<Property> areaGreaterThanOrEqual(BigDecimal minArea) {
    return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("area"), minArea);
  }
}
