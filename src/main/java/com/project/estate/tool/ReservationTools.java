package com.project.estate.tool;

import com.project.estate.dto.ai.ReservationToolSummary;
import com.project.estate.dto.response.ReservationResponse;
import com.project.estate.service.ReservationService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationTools {

  public static final String USER_ID_CONTEXT_KEY = "userId";
  private static final int MAX_RESERVATIONS = 5;

  private final ReservationService reservationService;

  @Tool(
      description =
          "Retrieve the currently logged-in user's recent property reservations and deposit statuses. "
              + "Does not take any user ID parameter because user identity is securely resolved by the server.")
  public List<ReservationToolSummary> getMyReservations(ToolContext toolContext) {
    String userId = extractUserId(toolContext);
    if (userId == null) {
      log.warn("[AI_TOOL] getMyReservations invoked without authenticated userId in ToolContext");
      throw new IllegalStateException(
          "User is not logged in. Please politely ask the user to log in to check their reservations.");
    }

    Page<ReservationResponse> page =
        reservationService.getReservationsByUserId(
            userId, PageRequest.of(0, MAX_RESERVATIONS, Sort.by(Sort.Direction.DESC, "createdAt")));

    List<ReservationToolSummary> summaries =
        page.getContent().stream().map(this::toSummary).toList();
    log.info(
        "[AI_TOOL] getMyReservations(userId={}) -> returned {} reservation(s)",
        userId,
        summaries.size());
    return summaries;
  }

  private static String extractUserId(ToolContext toolContext) {
    if (toolContext == null || toolContext.getContext() == null) {
      return null;
    }
    Object raw = toolContext.getContext().get(USER_ID_CONTEXT_KEY);
    if (raw instanceof String s && !s.isBlank()) {
      return s.trim();
    }
    return null;
  }

  private ReservationToolSummary toSummary(ReservationResponse r) {
    return ReservationToolSummary.builder()
        .reservationId(r.id())
        .propertyId(r.property() != null ? r.property().id() : null)
        .propertyTitle(r.property() != null ? r.property().title() : null)
        .status(r.status())
        .depositAmountVnd(r.depositAmount())
        .expiresAt(r.expiresAt())
        .createdAt(r.createdAt())
        .build();
  }
}
