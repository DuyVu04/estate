package com.project.estate.tool;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.dto.ai.ReservationToolSummary;
import com.project.estate.dto.response.PropertyResponse;
import com.project.estate.dto.response.ReservationResponse;
import com.project.estate.enums.ReservationStatus;
import com.project.estate.service.ReservationService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class ReservationToolsTest {

  static class StubReservationService extends ReservationService {
    String capturedUserId;
    Page<ReservationResponse> pageToReturn = Page.empty();

    StubReservationService() {
      super(null, null, null, null, null, null, null);
    }

    @Override
    public Page<ReservationResponse> getReservationsByUserId(String userId, Pageable pageable) {
      this.capturedUserId = userId;
      return pageToReturn;
    }
  }

  @Test
  @DisplayName("getMyReservations reads userId strictly from ToolContext and maps summaries")
  void getMyReservations_AuthenticatedToolContext_ReturnsSummaries() {
    StubReservationService stubService = new StubReservationService();
    ReservationResponse sample =
        ReservationResponse.builder()
            .id("res-001")
            .property(PropertyResponse.builder().id("prop-10").title("Penthouse Quận 2").build())
            .status(ReservationStatus.DEPOSIT_PAID)
            .depositAmount(new BigDecimal("100000000"))
            .expiresAt(LocalDateTime.of(2026, 12, 10, 12, 0))
            .createdAt(LocalDateTime.of(2026, 12, 4, 10, 0))
            .build();
    stubService.pageToReturn = new PageImpl<>(List.of(sample));

    ReservationTools tools = new ReservationTools(stubService);
    ToolContext ctx =
        new ToolContext(Map.of(ReservationTools.USER_ID_CONTEXT_KEY, "user-uuid-999"));

    List<ReservationToolSummary> result = tools.getMyReservations(ctx);

    assertEquals("user-uuid-999", stubService.capturedUserId);
    assertEquals(1, result.size());
    assertEquals("res-001", result.get(0).reservationId());
    assertEquals("Penthouse Quận 2", result.get(0).propertyTitle());
    assertEquals(ReservationStatus.DEPOSIT_PAID, result.get(0).status());
  }

  @Test
  @DisplayName("getMyReservations rejects missing or empty userId in ToolContext")
  void getMyReservations_MissingUserId_ThrowsIllegalStateException() {
    ReservationTools tools = new ReservationTools(new StubReservationService());

    assertThrows(IllegalStateException.class, () -> tools.getMyReservations(null));
    assertThrows(
        IllegalStateException.class, () -> tools.getMyReservations(new ToolContext(Map.of())));
  }
}
