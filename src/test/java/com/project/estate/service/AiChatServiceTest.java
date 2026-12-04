package com.project.estate.service;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

class AiChatServiceTest {

  static class StubChatModel implements ChatModel {
    final List<Prompt> capturedPrompts = new ArrayList<>();

    @Override
    public org.springframework.ai.chat.model.ChatResponse call(Prompt prompt) {
      capturedPrompts.add(prompt);
      List<Message> instructions = prompt.getInstructions();
      String lastUserText = instructions.get(instructions.size() - 1).getText();
      return new org.springframework.ai.chat.model.ChatResponse(
          List.of(new Generation(new AssistantMessage("AI reply to: " + lastUserText))));
    }

    @Override
    public Flux<org.springframework.ai.chat.model.ChatResponse> stream(Prompt prompt) {
      capturedPrompts.add(prompt);
      return Flux.just(
          new org.springframework.ai.chat.model.ChatResponse(
              List.of(new Generation(new AssistantMessage("Xin ")))),
          new org.springframework.ai.chat.model.ChatResponse(
              List.of(new Generation(new AssistantMessage("chào Vũ!")))));
    }
  }

  private AiChatService createService(StubChatModel stubModel, int maxMessages) {
    ChatMemory chatMemory =
        MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .maxMessages(maxMessages)
            .build();
    ChatClient chatClient =
        ChatClient.builder(stubModel)
            .defaultSystem("System guardrail")
            .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
            .build();
    return new AiChatService(chatClient, chatMemory);
  }

  @Test
  @DisplayName(
      "Should auto-generate UUID conversationId when omitted and retain context across turns")
  void chat_RetainsConversationMemoryAcrossTurns() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, 20);

    // Turn 1: omit conversationId -> generates 36-char UUID
    ChatResponse firstTurn = service.chat(null, "Tôi tên là Vũ, ngân sách 15 tỷ");
    String conversationId = firstTurn.conversationId();

    assertNotNull(conversationId);
    assertEquals(36, conversationId.length());
    assertEquals("AI reply to: Tôi tên là Vũ, ngân sách 15 tỷ", firstTurn.answer());

    // Turn 2: pass same conversationId -> Advisor injects Turn 1 history into prompt
    ChatResponse secondTurn = service.chat(conversationId, "Ngân sách tôi vừa nói là bao nhiêu?");
    assertEquals(conversationId, secondTurn.conversationId());
    assertEquals("AI reply to: Ngân sách tôi vừa nói là bao nhiêu?", secondTurn.answer());

    // Prompt on Turn 2 must contain System + Turn1 User + Turn1 Assistant + Turn2 User (4 messages)
    Prompt secondPrompt = stubModel.capturedPrompts.get(1);
    assertEquals(4, secondPrompt.getInstructions().size());

    // Stored history contains 4 messages (USER, ASSISTANT, USER, ASSISTANT)
    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(4, history.size());
    assertEquals("USER", history.get(0).role());
    assertEquals("Tôi tên là Vũ, ngân sách 15 tỷ", history.get(0).content());
    assertEquals("ASSISTANT", history.get(1).role());
    assertEquals("USER", history.get(2).role());
    assertEquals("ASSISTANT", history.get(3).role());
  }

  @Test
  @DisplayName("Should aggregate streamed chunks into ChatMemory and clear conversation history")
  void streamChat_SavesAggregatedReplyAndClearRemovesHistory() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, 20);
    String conversationId = "conv-stream-001";

    List<String> chunks =
        service.streamChat(conversationId, "Chào sàn ThompBui").collectList().block();

    assertNotNull(chunks);
    assertEquals("Xin chào Vũ!", String.join("", chunks));

    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(2, history.size());
    assertEquals("USER", history.get(0).role());
    assertEquals("ASSISTANT", history.get(1).role());
    assertEquals("Xin chào Vũ!", history.get(1).content());

    service.clearConversationHistory(conversationId);
    assertTrue(service.getConversationHistory(conversationId).isEmpty());
  }

  @Test
  @DisplayName("Should evict oldest messages when exceeding maxMessages window")
  void chat_SlidingWindowEvictsOldMessages() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, 4);
    String conversationId = "conv-window-test";

    service.chat(conversationId, "Turn 1");
    service.chat(conversationId, "Turn 2");
    service.chat(conversationId, "Turn 3"); // Total 6 messages -> window trims to latest 4

    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(4, history.size());
    assertEquals("Turn 2", history.get(0).content());
    assertEquals("Turn 3", history.get(2).content());
  }
}
