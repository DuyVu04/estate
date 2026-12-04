package com.project.estate.service.ai;

import com.project.estate.config.ai.AiProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeIngestionService {

  public static final String SOURCE_TYPE_POLICY = "policy";
  private static final String KNOWLEDGE_RESOURCE_PATTERN = "classpath*:knowledge/*.md";

  private final VectorStore vectorStore;
  private final AiProperties aiProperties;

  @Async
  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    if (!aiProperties.rag().autoIngestOnStartup()) {
      log.debug("[AI_INGEST] Skipping startup knowledge ingestion (auto-ingest-on-startup=false)");
      return;
    }
    try {
      int chunks = reindexAllKnowledge();
      log.info("[AI_INGEST] Startup knowledge ingestion completed ({} chunks)", chunks);
    } catch (Exception ex) {
      log.warn(
          "[AI_INGEST] Startup knowledge ingestion skipped (embedding model may be offline): {}",
          ex.getMessage());
    }
  }

  public int reindexAllKnowledge() {
    PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    Resource[] resources;
    try {
      resources = resolver.getResources(KNOWLEDGE_RESOURCE_PATTERN);
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to scan classpath knowledge markdown files", ex);
    }

    TokenTextSplitter splitter = TokenTextSplitter.builder().build();
    List<Document> chunksToIndex = new ArrayList<>();

    for (Resource resource : resources) {
      String filename =
          resource.getFilename() != null ? resource.getFilename() : resource.getDescription();
      MarkdownDocumentReaderConfig readerConfig =
          MarkdownDocumentReaderConfig.builder()
              .withHorizontalRuleCreateDocument(true)
              .withIncludeBlockquote(true)
              .withAdditionalMetadata(PropertyDocumentMapper.SOURCE_TYPE_KEY, SOURCE_TYPE_POLICY)
              .withAdditionalMetadata("source", filename)
              .build();

      List<Document> rawDocs = new MarkdownDocumentReader(resource, readerConfig).get();
      List<Document> splitDocs = splitter.apply(rawDocs);

      for (int i = 0; i < splitDocs.size(); i++) {
        Document chunk = splitDocs.get(i);
        String deterministicId =
            UUID.nameUUIDFromBytes(
                    ("policy:" + filename + ":" + i).getBytes(StandardCharsets.UTF_8))
                .toString();
        Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());
        metadata.put(PropertyDocumentMapper.SOURCE_TYPE_KEY, SOURCE_TYPE_POLICY);
        metadata.put("source", filename);
        metadata.put("chunk_index", i);
        chunksToIndex.add(new Document(deterministicId, chunk.getText(), metadata));
      }
    }

    FilterExpressionBuilder b = new FilterExpressionBuilder();
    vectorStore.delete(b.eq(PropertyDocumentMapper.SOURCE_TYPE_KEY, SOURCE_TYPE_POLICY).build());

    if (!chunksToIndex.isEmpty()) {
      vectorStore.add(chunksToIndex);
    }

    log.info(
        "[AI_INGEST] Reindexed {} policy chunk(s) from {} markdown file(s)",
        chunksToIndex.size(),
        resources.length);
    return chunksToIndex.size();
  }
}
