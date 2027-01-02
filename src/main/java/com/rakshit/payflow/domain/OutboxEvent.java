package com.rakshit.payflow.domain;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(name = "outbox")
public class OutboxEvent {
    @Id private UUID id;
    @Column(name="aggregate_id", nullable=false) private UUID aggregateId;
    @Column(name="event_type", nullable=false, length=64) private String eventType;
    @Column(nullable=false) private String payload;
    @Column(name="published_at") private Instant publishedAt;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    protected OutboxEvent() {}
    public OutboxEvent(UUID aggregateId, String eventType, String payload) {
        this.id = UUID.randomUUID();
        this.aggregateId = aggregateId; this.eventType = eventType; this.payload = payload;
        this.createdAt = Instant.now();
    }
    public void markPublished() { this.publishedAt = Instant.now(); }
    public UUID getId(){return id;} public UUID getAggregateId(){return aggregateId;}
    public String getEventType(){return eventType;} public String getPayload(){return payload;}
    public Instant getPublishedAt(){return publishedAt;} public Instant getCreatedAt(){return createdAt;}
}
