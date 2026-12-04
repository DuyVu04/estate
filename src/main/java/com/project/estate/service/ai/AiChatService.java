package com.project.estate.service.ai;

import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import com.project.estate.tool.ReservationTools;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Slf4j
@Service
public class AiChatService {

  private final ChatClient chatClient;
  private final ChatMemory chatMemory;
  private final ReservationTools reservationTools;
  @Nullable private final RetrievalAugmentationAdvisor policyRagAdvisor;

  public AiChatService(
      ChatClient chatClient, ChatMemory chatMemory, ReservationTools reservationTools) {
    this(chatClient, chatMemory, reservationTools, null);
  }

  @Autowired
  public AiChatService(
      ChatClient chatClient,
      ChatMemory chatMemory,
      ReservationTools reservationTools,
      @Nullable @Qualifier("policyRagAdvisor") RetrievalAugmentationAdvisor policyRagAdvisor) {
    this.chatClient = chatClient;
    this.chatMemory = chatMemory;
    this.reservationTools = reservationTools;
    this.policyRagAdvisor = policyRagAdvisor;
  }

  public ChatResponse chat(String resolvedConversationId, String message) {
    return chat(resolvedConversationId, null, message);
  }

  public ChatResponse chat(
      String resolvedConversationId, @Nullable String authenticatedUserId, String message) {
    log.debug(
        "Processing AI chat for conversationId={}, authenticated={}",
        resolvedConversationId,
        authenticatedUserId != null);

    ChatClient.ChatClientRequestSpec requestSpec =
        buildRequestSpec(resolvedConversationId, authenticatedUserId, message);

    String answer = requestSpec.call().content();
    return ChatResponse.builder().conversationId(resolvedConversationId).answer(answer).build();
  }

  public ChatResponse askKnowledge(
      String resolvedConversationId, @Nullable String authenticatedUserId, String question) {
    log.debug("Processing AI policy RAG query for conversationId={}", resolvedConversationId);

    ChatClient.ChatClientRequestSpec requestSpec =
        buildRequestSpec(resolvedConversationId, authenticatedUserId, question);
    if (policyRagAdvisor != null) {
      requestSpec = requestSpec.advisors(policyRagAdvisor);
    }

    String answer = requestSpec.call().content();
    return ChatResponse.builder().conversationId(resolvedConversationId).answer(answer).build();
  }

  public Flux<String> streamChat(String resolvedConversationId, String message) {
    return streamChat(resolvedConversationId, null, message);
  }

  public Flux<String> streamChat(
      String resolvedConversationId, @Nullable String authenticatedUserId, String message) {
    log.debug(
        "Processing AI streaming chat for conversationId={}, authenticated={}",
        resolvedConversationId,
        authenticatedUserId != null);

    return buildRequestSpec(resolvedConversationId, authenticatedUserId, message).stream()
        .content();
  }

  public List<ChatHistoryMessageResponse> getConversationHistory(String conversationId) {
    return chatMemory.get(conversationId.trim()).stream()
        .map(
            msg ->
                ChatHistoryMessageResponse.builder()
                    .role(msg.getMessageType().name())
                    .content(msg.getText())
                    .build())
        .toList();
  }

  public void clearConversationHistory(String conversationId) {
    String trimmedId = conversationId.trim();
    log.info("Clearing AI chat memory for conversationId={}", trimmedId);
    chatMemory.clear(trimmedId);
  }

  private ChatClient.ChatClientRequestSpec buildRequestSpec(
      String resolvedConversationId, @Nullable String authenticatedUserId, String message) {
    ChatClient.ChatClientRequestSpec spec =
        chatClient
            .prompt()
            .user(message)
            .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, resolvedConversationId));

    if (authenticatedUserId != null && !authenticatedUserId.isBlank()) {
      spec =
          spec.tools(reservationTools)
              .toolContext(
                  Map.of(ReservationTools.USER_ID_CONTEXT_KEY, authenticatedUserId.trim()));
    }
    return spec;
  }
}
