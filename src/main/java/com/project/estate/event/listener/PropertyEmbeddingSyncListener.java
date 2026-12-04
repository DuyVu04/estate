package com.project.estate.event.listener;

import com.project.estate.event.PropertyChangedEvent;
import com.project.estate.service.ai.PropertyIngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class PropertyEmbeddingSyncListener {

  private final PropertyIngestionService propertyIngestionService;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void handlePropertyChanged(PropertyChangedEvent event) {
    try {
      if (event.changeType() == PropertyChangedEvent.ChangeType.DELETE) {
        propertyIngestionService.deletePropertyEmbedding(event.propertyId());
      } else {
        propertyIngestionService.syncProperty(event.propertyId());
      }
    } catch (Exception ex) {
      log.warn(
          "[AI_SYNC_LISTENER] Async vector sync failed for propertyId={} (changeType={}): {}",
          event.propertyId(),
          event.changeType(),
          ex.getMessage());
    }
  }
}
