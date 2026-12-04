package com.project.estate.service.ai;

import com.project.estate.entity.Property;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.repository.PropertyRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PropertyIngestionService {

  private static final Set<PropertyStatus> INDEXABLE_STATUSES =
      Set.of(PropertyStatus.AVAILABLE, PropertyStatus.RESERVED);

  private final PropertyRepository propertyRepository;
  private final PropertyDocumentMapper documentMapper;
  private final VectorStore vectorStore;

  @Transactional(readOnly = true)
  public void syncProperty(String propertyId) {
    Optional<Property> optionalProperty = propertyRepository.findById(propertyId);
    if (optionalProperty.isEmpty()) {
      deletePropertyEmbedding(propertyId);
      return;
    }

    Property property = optionalProperty.get();
    if (property.getStatus() == null || !INDEXABLE_STATUSES.contains(property.getStatus())) {
      log.debug(
          "[AI_INGEST] Removing non-indexable propertyId={} (status={}) from VectorStore",
          propertyId,
          property.getStatus());
      deletePropertyEmbedding(propertyId);
      return;
    }

    String docId = documentMapper.toDocumentId(propertyId);
    Document doc = documentMapper.toDocument(property);
    vectorStore.delete(List.of(docId));
    vectorStore.add(List.of(doc));
    log.info("[AI_INGEST] Upserted property embedding for propertyId={}", propertyId);
  }

  public void deletePropertyEmbedding(String propertyId) {
    String docId = documentMapper.toDocumentId(propertyId);
    vectorStore.delete(List.of(docId));
    log.info("[AI_INGEST] Deleted property embedding for propertyId={}", propertyId);
  }

  @Transactional(readOnly = true)
  public int reindexAllProperties() {
    FilterExpressionBuilder b = new FilterExpressionBuilder();
    vectorStore.delete(
        b.eq(PropertyDocumentMapper.SOURCE_TYPE_KEY, PropertyDocumentMapper.SOURCE_TYPE_PROPERTY)
            .build());

    List<Document> docs =
        propertyRepository.findAll().stream()
            .filter(p -> p.getStatus() != null && INDEXABLE_STATUSES.contains(p.getStatus()))
            .map(documentMapper::toDocument)
            .toList();

    if (!docs.isEmpty()) {
      vectorStore.add(docs);
    }
    log.info("[AI_INGEST] Reindexed {} active/reserved properties into VectorStore", docs.size());
    return docs.size();
  }
}
