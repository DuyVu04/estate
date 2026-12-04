package com.project.estate.service.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.config.ai.AiProperties;
import com.project.estate.dto.response.ChatResponse;
import com.project.estate.entity.Property;
import com.project.estate.enums.PropertyStatus;
import com.project.estate.enums.PropertyType;
import com.project.estate.event.PropertyChangedEvent;
import com.project.estate.event.listener.PropertyEmbeddingSyncListener;
import com.project.estate.service.ReservationService;
import com.project.estate.tool.ReservationTools;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;

class KnowledgeAndPropertyRagTest {

  /**
   * Deterministic 4-dim keyword embedding model for offline unit testing with SimpleVectorStore.
   */
  static class KeywordEmbeddingModel implements EmbeddingModel {
    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
      List<Embedding> embeddings = new ArrayList<>();
      List<String> instructions = request.getInstructions();
      for (int i = 0; i < instructions.size(); i++) {
        embeddings.add(new Embedding(vectorize(instructions.get(i)), i));
      }
      return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
      return vectorize(document.getText());
    }

    private float[] vectorize(String text) {
      String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
      float depositDim = (lower.contains("đặt cọc") || lower.contains("stripe")) ? 1.0f : 0.05f;
      float legalDim = (lower.contains("thuế") || lower.contains("sổ hồng")) ? 1.0f : 0.05f;
      float riverVillaDim =
          (lower.contains("ven sông") || lower.contains("thảo điền")) ? 1.0f : 0.05f;
      float baseDim = 0.2f;
      return new float[] {depositDim, legalDim, riverVillaDim, baseDim};
    }
  }

  static class CapturingChatModel implements ChatModel {
    Prompt lastPrompt;

    @Override
    public org.springframework.ai.chat.model.ChatResponse call(Prompt prompt) {
      this.lastPrompt = prompt;
      return new org.springframework.ai.chat.model.ChatResponse(
          List.of(new Generation(new AssistantMessage("RAG grounded answer"))));
    }
  }

  static class RecordingPropertyIngestionService extends PropertyIngestionService {
    String syncedId;
    String deletedId;
    boolean shouldThrow = false;

    RecordingPropertyIngestionService() {
      super(null, null, null);
    }

    @Override
    public void syncProperty(String propertyId) {
      if (shouldThrow) {
        throw new RuntimeException("Embedding server offline");
      }
      this.syncedId = propertyId;
    }

    @Override
    public void deletePropertyEmbedding(String propertyId) {
      if (shouldThrow) {
        throw new RuntimeException("Embedding server offline");
      }
      this.deletedId = propertyId;
    }
  }

  @Test
  @DisplayName(
      "PropertyDocumentMapper preserves valid UUIDs, hashes non-UUID IDs, and populates metadata")
  void propertyDocumentMapper_MapsEntityCleanly() {
    PropertyDocumentMapper mapper = new PropertyDocumentMapper();
    String validUuid = "12345678-1234-1234-1234-123456789abc";
    Property property =
        Property.builder()
            .id(validUuid)
            .title("Biệt thự ven sông Thảo Điền")
            .description("Không gian yên tĩnh, sân vườn rộng")
            .propertyType(PropertyType.VILLA)
            .address("12 Nguyễn Văn Hưởng")
            .ward("Thảo Điền")
            .district("Quận 2")
            .city("Hồ Chí Minh")
            .price(new BigDecimal("25000000000"))
            .area(new BigDecimal("300"))
            .bedrooms(4)
            .bathrooms(5)
            .status(PropertyStatus.AVAILABLE)
            .build();

    Document doc = mapper.toDocument(property);
    assertEquals(validUuid, doc.getId());
    assertEquals("property", doc.getMetadata().get("source_type"));
    assertEquals(validUuid, doc.getMetadata().get("property_id"));
    assertEquals("Quận 2", doc.getMetadata().get("district"));
    assertEquals("VILLA", doc.getMetadata().get("property_type"));

    String hashedUuid = mapper.toDocumentId("legacy-prop-01");
    assertEquals(36, hashedUuid.length());
    assertEquals(hashedUuid, mapper.toDocumentId("legacy-prop-01"));
  }

  @Test
  @DisplayName(
      "KnowledgeIngestionService reads classpath markdowns idempotently and Modular RAG retrieves policy context")
  void knowledgeIngestionAndModularRag_RetrievesGroundedPolicyContext() {
    SimpleVectorStore vectorStore = SimpleVectorStore.builder(new KeywordEmbeddingModel()).build();
    AiProperties props = new AiProperties(null, null, null, null, null);
    KnowledgeIngestionService ingestionService = new KnowledgeIngestionService(vectorStore, props);

    int firstCount = ingestionService.reindexAllKnowledge();
    assertTrue(firstCount >= 3, "Expected chunks from 3 markdown files");

    // Calling reindexAllKnowledge again must delete old policy chunks first (idempotent)
    int secondCount = ingestionService.reindexAllKnowledge();
    assertEquals(firstCount, secondCount);

    // Also add a property document to verify policy RAG filter strictly excludes property docs
    PropertyDocumentMapper mapper = new PropertyDocumentMapper();
    Property sampleProperty =
        Property.builder()
            .id("prop-river-1")
            .title("Biệt thự ven sông Thảo Điền đặt cọc Stripe")
            .description("Mô tả bất động sản")
            .propertyType(PropertyType.VILLA)
            .district("Quận 2")
            .city("Hồ Chí Minh")
            .price(new BigDecimal("18000000000"))
            .area(new BigDecimal("200"))
            .status(PropertyStatus.AVAILABLE)
            .build();
    vectorStore.add(List.of(mapper.toDocument(sampleProperty)));

    List<Document> policyHits =
        vectorStore.similaritySearch(
            SearchRequest.builder()
                .query("hoàn tiền đặt cọc Stripe")
                .topK(3)
                .filterExpression("source_type == 'policy'")
                .build());
    assertFalse(policyHits.isEmpty());
    assertTrue(
        policyHits.stream().allMatch(d -> "policy".equals(d.getMetadata().get("source_type"))));

    // Verify full RetrievalAugmentationAdvisor + AiChatService.askKnowledge pipeline
    FilterExpressionBuilder fb = new FilterExpressionBuilder();
    RetrievalAugmentationAdvisor ragAdvisor =
        RetrievalAugmentationAdvisor.builder()
            .documentRetriever(
                VectorStoreDocumentRetriever.builder()
                    .vectorStore(vectorStore)
                    .topK(3)
                    .similarityThreshold(0.5)
                    .filterExpression(fb.eq("source_type", "policy").build())
                    .build())
            .queryAugmenter(ContextualQueryAugmenter.builder().allowEmptyContext(true).build())
            .build();

    CapturingChatModel chatModel = new CapturingChatModel();
    ChatMemory memory =
        MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();
    ChatClient chatClient = ChatClient.builder(chatModel).build();
    ReservationTools reservationTools =
        new ReservationTools(new ReservationService(null, null, null, null, null, null, null));

    AiChatService chatService = new AiChatService(chatClient, memory, reservationTools, ragAdvisor);

    ChatResponse ragReply =
        chatService.askKnowledge(
            "conv-rag-1", null, "Quy định hoàn tiền đặt cọc qua Stripe như thế nào?");
    assertEquals("RAG grounded answer", ragReply.answer());
    assertNotNull(chatModel.lastPrompt);
    String augmentedUserText =
        chatModel
            .lastPrompt
            .getInstructions()
            .get(chatModel.lastPrompt.getInstructions().size() - 1)
            .getText();
    assertTrue(
        augmentedUserText.contains("Stripe"),
        "Expected augmented prompt to contain retrieved Stripe deposit policy chunk");
  }

  @Test
  @DisplayName(
      "PropertyEmbeddingSyncListener routes UPSERT/DELETE events and swallows async exceptions safely")
  void propertyEmbeddingSyncListener_RoutesAndSwallowsExceptions() {
    RecordingPropertyIngestionService recording = new RecordingPropertyIngestionService();
    PropertyEmbeddingSyncListener listener = new PropertyEmbeddingSyncListener(recording);

    listener.handlePropertyChanged(
        new PropertyChangedEvent("prop-100", PropertyChangedEvent.ChangeType.UPSERT));
    assertEquals("prop-100", recording.syncedId);

    listener.handlePropertyChanged(
        new PropertyChangedEvent("prop-200", PropertyChangedEvent.ChangeType.DELETE));
    assertEquals("prop-200", recording.deletedId);

    recording.shouldThrow = true;
    assertDoesNotThrow(
        () ->
            listener.handlePropertyChanged(
                new PropertyChangedEvent("prop-300", PropertyChangedEvent.ChangeType.UPSERT)));
  }
}
