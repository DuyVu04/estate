package com.project.estate.service;

import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService {

  private final ChatClient chatClient;
  private final ChatMemory chatMemory;

  public String resolveConversationId(String conversationId) {
    if (conversationId == null || conversationId.isBlank()) {
      return UUID.randomUUID().toString();
    }
    return conversationId.trim();
  }

  public ChatResponse chat(String conversationId, String message) {
    String resolvedId = resolveConversationId(conversationId);
    log.debug("Processing AI chat for conversationId={}", resolvedId);

    String answer =
        chatClient
            .prompt()
            .user(message)
            .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, resolvedId))
            .call()
            .content();

    return ChatResponse.builder().conversationId(resolvedId).answer(answer).build();
  }

  public Flux<String> streamChat(String conversationId, String message) {
    String resolvedId = resolveConversationId(conversationId);
    log.debug("Processing AI streaming chat for conversationId={}", resolvedId);

    return chatClient
        .prompt()
        .user(message)
        .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, resolvedId))
        .stream()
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
}
