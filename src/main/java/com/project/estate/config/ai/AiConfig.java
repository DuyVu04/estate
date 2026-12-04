package com.project.estate.config.ai;

import com.project.estate.service.ai.KnowledgeIngestionService;
import com.project.estate.service.ai.PropertyDocumentMapper;
import com.project.estate.tool.PropertyTools;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
@RequiredArgsConstructor
public class AiConfig {

  @Value("classpath:/prompts/domain-guardrail.st")
  private Resource guardrailResource;

  @Value("classpath:/prompts/property-search-extraction.st")
  private Resource searchExtractionResource;

  private final AiProperties aiProperties;

  @Bean
  public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository) {
    return MessageWindowChatMemory.builder()
        .chatMemoryRepository(chatMemoryRepository)
        .maxMessages(aiProperties.memory().maxMessages())
        .build();
  }

  @Bean
  @Primary
  public ChatClient chatClient(
      ChatClient.Builder builder, ChatMemory chatMemory, PropertyTools propertyTools) {
    return builder
        .clone()
        .defaultSystem(s -> s.text(guardrailResource).param("domain", aiProperties.domain()))
        .defaultTools(propertyTools)
        .defaultAdvisors(
            MessageChatMemoryAdvisor.builder(chatMemory).order(0).build(),
            new SimpleLoggerAdvisor())
        .build();
  }

  /**
   * Modular RAG Advisor strictly scoped to internal policy/legal documents ({@code source_type ==
   * 'policy'}). Applied per-request on knowledge Q&A endpoints after {@code
   * MessageChatMemoryAdvisor}.
   */
  @Bean("policyRagAdvisor")
  public RetrievalAugmentationAdvisor policyRagAdvisor(VectorStore vectorStore) {
    FilterExpressionBuilder filterBuilder = new FilterExpressionBuilder();
    VectorStoreDocumentRetriever retriever =
        VectorStoreDocumentRetriever.builder()
            .vectorStore(vectorStore)
            .topK(aiProperties.rag().topK())
            .similarityThreshold(aiProperties.rag().similarityThreshold())
            .filterExpression(
                filterBuilder
                    .eq(
                        PropertyDocumentMapper.SOURCE_TYPE_KEY,
                        KnowledgeIngestionService.SOURCE_TYPE_POLICY)
                    .build())
            .build();

    return RetrievalAugmentationAdvisor.builder()
        .documentRetriever(retriever)
        .queryAugmenter(ContextualQueryAugmenter.builder().allowEmptyContext(true).build())
        .order(10)
        .build();
  }

  /**
   * Stateless, deterministic ChatClient dedicated to Structured Output extraction (no chat memory,
   * no tools, temperature 0.0, Qwen thinking disabled so JSON output is never polluted by {@code
   * <think>} blocks).
   */
  @Bean("extractionChatClient")
  public ChatClient extractionChatClient(ChatClient.Builder builder) {
    return builder
        .clone()
        .defaultSystem(searchExtractionResource)
        .defaultOptions(OllamaChatOptions.builder().temperature(0.0).disableThinking())
        .defaultAdvisors(new SimpleLoggerAdvisor())
        .build();
  }
}
