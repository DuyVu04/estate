package com.project.estate.service.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.dto.response.ReservationResponse;
import com.project.estate.enums.ReservationStatus;
import com.project.estate.service.ReservationService;
import com.project.estate.tool.ReservationTools;
import java.math.BigDecimal;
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
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import reactor.core.publisher.Flux;

class AiChatServiceTest {

  static class StubChatModel implements ChatModel {
    final List<Prompt> capturedPrompts = new ArrayList<>();
    boolean simulateReservationToolCall = false;

    @Override
    public ChatOptions getOptions() {
      return ToolCallingChatOptions.builder().build();
    }

    @Override
    public org.springframework.ai.chat.model.ChatResponse call(Prompt prompt) {
      capturedPrompts.add(prompt);
      List<Message> instructions = prompt.getInstructions();
      Message lastMsg = instructions.get(instructions.size() - 1);

      if (simulateReservationToolCall && !(lastMsg instanceof ToolResponseMessage)) {
        AssistantMessage toolCallMsg =
            AssistantMessage.builder()
                .content("")
                .toolCalls(
                    List.of(
                        new AssistantMessage.ToolCall(
                            "call-1", "function", "getMyReservations", "{}")))
                .build();
        return new org.springframework.ai.chat.model.ChatResponse(
            List.of(new Generation(toolCallMsg)));
      }

      if (lastMsg instanceof ToolResponseMessage toolResponse) {
        String payload = toolResponse.getResponses().get(0).responseData();
        return new org.springframework.ai.chat.model.ChatResponse(
            List.of(new Generation(new AssistantMessage("Tool result processed: " + payload))));
      }

      return new org.springframework.ai.chat.model.ChatResponse(
          List.of(new Generation(new AssistantMessage("AI reply to: " + lastMsg.getText()))));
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

  static class StubReservationService extends ReservationService {
    String capturedUserId;

    StubReservationService() {
      super(null, null, null, null, null, null, null);
    }

    @Override
    public Page<ReservationResponse> getReservationsByUserId(String userId, Pageable pageable) {
      this.capturedUserId = userId;
      ReservationResponse sample =
          ReservationResponse.builder()
              .id("res-777")
              .property(PropertyResponse.builder().id("prop-1").title("Villa Quận 2").build())
              .status(ReservationStatus.ACTIVE)
              .depositAmount(new BigDecimal("50000000"))
              .build();
      return new PageImpl<>(List.of(sample));
    }
  }

  private AiChatService createService(
      StubChatModel stubModel, StubReservationService reservationService, int maxMessages) {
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
    return new AiChatService(chatClient, chatMemory, new ReservationTools(reservationService));
  }

  @Test
  @DisplayName("Should retain context across multiple turns for the resolved conversationId")
  void chat_RetainsConversationMemoryAcrossTurns() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, new StubReservationService(), 20);
    String conversationId = "11111111-2222-3333-4444-555555555555";

    ChatResponse firstTurn = service.chat(conversationId, "Tôi tên là Vũ, ngân sách 15 tỷ");
    assertEquals(conversationId, firstTurn.conversationId());
    assertEquals("AI reply to: Tôi tên là Vũ, ngân sách 15 tỷ", firstTurn.answer());

    ChatResponse secondTurn = service.chat(conversationId, "Ngân sách tôi vừa nói là bao nhiêu?");
    assertEquals(conversationId, secondTurn.conversationId());
    assertEquals("AI reply to: Ngân sách tôi vừa nói là bao nhiêu?", secondTurn.answer());

    Prompt secondPrompt = stubModel.capturedPrompts.get(1);
    assertEquals(4, secondPrompt.getInstructions().size());

    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(4, history.size());
    assertEquals("USER", history.get(0).role());
    assertEquals("ASSISTANT", history.get(1).role());
    assertEquals("USER", history.get(2).role());
    assertEquals("ASSISTANT", history.get(3).role());
  }

  @Test
  @DisplayName(
      "Agent Loop: Should execute getMyReservations tool with authenticated userId via ToolContext")
  void chat_ExecutesAuthenticatedReservationToolLoop() {
    StubChatModel stubModel = new StubChatModel();
    stubModel.simulateReservationToolCall = true;
    StubReservationService stubReservationService = new StubReservationService();
    AiChatService service = createService(stubModel, stubReservationService, 20);

    ChatResponse response =
        service.chat("conv-agent-1", "auth-user-42", "Kiểm tra lịch đặt cọc của tôi");

    assertEquals("auth-user-42", stubReservationService.capturedUserId);
    assertTrue(response.answer().contains("res-777"));
    assertTrue(response.answer().contains("Villa Quận 2"));
    assertEquals(2, stubModel.capturedPrompts.size());
  }

  @Test
  @DisplayName("Should aggregate streamed chunks into ChatMemory and clear conversation history")
  void streamChat_SavesAggregatedReplyAndClearRemovesHistory() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, new StubReservationService(), 20);
    String conversationId = "conv-stream-001";

    List<String> chunks =
        service.streamChat(conversationId, "Chào sàn ThompBui").collectList().block();

    assertNotNull(chunks);
    assertEquals("Xin chào Vũ!", String.join("", chunks));

    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(2, history.size());
    assertEquals("Xin chào Vũ!", history.get(1).content());

    service.clearConversationHistory(conversationId);
    assertTrue(service.getConversationHistory(conversationId).isEmpty());
  }

  @Test
  @DisplayName("Should evict oldest messages when exceeding maxMessages window")
  void chat_SlidingWindowEvictsOldMessages() {
    StubChatModel stubModel = new StubChatModel();
    AiChatService service = createService(stubModel, new StubReservationService(), 4);
    String conversationId = "conv-window-test";

    service.chat(conversationId, "Turn 1");
    service.chat(conversationId, "Turn 2");
    service.chat(conversationId, "Turn 3");

    List<ChatHistoryMessageResponse> history = service.getConversationHistory(conversationId);
    assertEquals(4, history.size());
    assertEquals("Turn 2", history.get(0).content());
    assertEquals("Turn 3", history.get(2).content());
  }
}
