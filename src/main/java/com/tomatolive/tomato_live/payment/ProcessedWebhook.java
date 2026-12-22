package com.tomatolive.tomato_live.payment;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "processed_webhooks")
public class ProcessedWebhook {

    @Id
    private String eventId;
    private Instant processedAt;

    public ProcessedWebhook() {}

    public ProcessedWebhook(String eventId) {
        this.eventId = eventId;
        this.processedAt = Instant.now();
    }

    public String getEventId() { return eventId; }
}
