package com.project.estate.dto.ai;

import com.project.estate.enums.ReservationStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record ReservationToolSummary(
    String reservationId,
    String propertyId,
    String propertyTitle,
    ReservationStatus status,
    BigDecimal depositAmountVnd,
    LocalDateTime expiresAt,
    LocalDateTime createdAt) {}
