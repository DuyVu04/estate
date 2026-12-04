package com.project.estate.service.ai;

import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import java.util.List;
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

  public ChatResponse chat(String resolvedConversationId, String message) {
    log.debug("Processing AI chat for conversationId={}", resolvedConversationId);

    String answer =
        chatClient
            .prompt()
            .user(message)
            .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, resolvedConversationId))
            .call()
            .content();

    return ChatResponse.builder().conversationId(resolvedConversationId).answer(answer).build();
  }

  public Flux<String> streamChat(String resolvedConversationId, String message) {
    log.debug("Processing AI streaming chat for conversationId={}", resolvedConversationId);

    return chatClient
        .prompt()
        .user(message)
        .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, resolvedConversationId))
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
