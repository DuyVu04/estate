package com.project.estate.service.ai;

import com.project.estate.entity.Property;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

/**
 * Adapter that transforms a domain {@link Property} entity into a Spring AI {@link Document} with
 * structured filterable metadata for {@code PgVectorStore}.
 */
@Component
public class PropertyDocumentMapper {

  public static final String SOURCE_TYPE_KEY = "source_type";
  public static final String SOURCE_TYPE_PROPERTY = "property";
  public static final String PROPERTY_ID_KEY = "property_id";

  public Document toDocument(Property property) {
    String docId = toDocumentId(property.getId());
    String content = buildSemanticContent(property);

    Map<String, Object> metadata = new HashMap<>();
    metadata.put(SOURCE_TYPE_KEY, SOURCE_TYPE_PROPERTY);
    metadata.put(PROPERTY_ID_KEY, property.getId());
    if (property.getDistrict() != null) {
      metadata.put("district", property.getDistrict());
    }
    if (property.getCity() != null) {
      metadata.put("city", property.getCity());
    }
    if (property.getPropertyType() != null) {
      metadata.put("property_type", property.getPropertyType().name());
    }
    if (property.getPrice() != null) {
      metadata.put("price", property.getPrice().doubleValue());
    }
    if (property.getBedrooms() != null) {
      metadata.put("bedrooms", property.getBedrooms());
    }
    if (property.getBathrooms() != null) {
      metadata.put("bathrooms", property.getBathrooms());
    }
    if (property.getArea() != null) {
      metadata.put("area", property.getArea().doubleValue());
    }
    if (property.getStatus() != null) {
      metadata.put("status", property.getStatus().name());
    }

    return new Document(docId, content, metadata);
  }

  /**
   * Ensures the document ID is always a valid UUID for {@code PgVectorStore} primary key {@code id
   * uuid}. Preserves native UUID property IDs and deterministically hashes non-UUID IDs.
   */
  public String toDocumentId(String propertyId) {
    String trimmed = propertyId.trim();
    try {
      return UUID.fromString(trimmed).toString();
    } catch (IllegalArgumentException ex) {
      return UUID.nameUUIDFromBytes(("property:" + trimmed).getBytes(StandardCharsets.UTF_8))
          .toString();
    }
  }

  private String buildSemanticContent(Property p) {
    return String.format(
        """
        Tiêu đề: %s
        Loại hình bất động sản: %s
        Vị trí: %s, %s, %s, %s
        Giá bán: %s VND
        Diện tích: %s m2 | Số phòng ngủ: %s | Số phòng tắm: %s
        Trạng thái: %s
        Mô tả chi tiết: %s""",
        nullSafe(p.getTitle()),
        p.getPropertyType() != null ? p.getPropertyType().name() : "",
        nullSafe(p.getAddress()),
        nullSafe(p.getWard()),
        nullSafe(p.getDistrict()),
        nullSafe(p.getCity()),
        p.getPrice() != null ? p.getPrice().toPlainString() : "0",
        p.getArea() != null ? p.getArea().toPlainString() : "0",
        p.getBedrooms() != null ? p.getBedrooms() : 0,
        p.getBathrooms() != null ? p.getBathrooms() : 0,
        p.getStatus() != null ? p.getStatus().name() : "",
        nullSafe(p.getDescription()));
  }

  private static String nullSafe(String value) {
    return value != null ? value : "";
  }
}
