package com.project.estate.config.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
    String domain, Memory memory, ConversationCookie conversationCookie, Rag rag, Mcp mcp) {

  private static final String DEFAULT_DOMAIN =
      "Bất động sản (Real Estate) và sàn giao dịch ThompBui Estates";

  public AiProperties {
    if (domain == null || domain.isBlank()) {
      domain = DEFAULT_DOMAIN;
    }
    if (memory == null) {
      memory = new Memory(20);
    }
    if (conversationCookie == null) {
      conversationCookie = new ConversationCookie("ai_conversation_id", Duration.ofDays(30));
    }
    if (rag == null) {
      rag = new Rag(4, 0.55, false);
    }
    if (mcp == null) {
      mcp = new Mcp("change-me");
    }
  }

  public record Memory(int maxMessages) {
    public Memory {
      if (maxMessages <= 0) {
        maxMessages = 20;
      }
    }
  }

  public record ConversationCookie(String name, Duration maxAge) {
    public ConversationCookie {
      if (name == null || name.isBlank()) {
        name = "ai_conversation_id";
      }
      if (maxAge == null || maxAge.isNegative() || maxAge.isZero()) {
        maxAge = Duration.ofDays(30);
      }
    }
  }

  public record Rag(int topK, double similarityThreshold, boolean autoIngestOnStartup) {
    public Rag {
      if (topK <= 0) {
        topK = 4;
      }
      if (similarityThreshold < 0.0 || similarityThreshold > 1.0) {
        similarityThreshold = 0.55;
      }
    }
  }

  public record Mcp(String apiKey) {
    public Mcp {
      if (apiKey == null || apiKey.isBlank()) {
        apiKey = "change-me";
      }
    }
  }
}
