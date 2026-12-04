package com.project.estate.event;

public record PropertyChangedEvent(String propertyId, ChangeType changeType) {

  public enum ChangeType {
    UPSERT,
    DELETE
  }
}
