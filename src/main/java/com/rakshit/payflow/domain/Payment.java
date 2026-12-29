package com.rakshit.payflow.domain;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
@Entity
@Table(name = "payments")
public class Payment {
    @Id private UUID id;
    @Column(name="idempotency_key", nullable=false, unique=true, length=128) private String idempotencyKey;
    @Column(name="payload_hash", nullable=false, length=64) private String payloadHash;
    @Column(name="customer_id", nullable=false, length=64) private String customerId;
    @Column(name="subscription_id", nullable=false, length=64) private String subscriptionId;
    @Column(nullable=false, precision=19, scale=2) private BigDecimal amount;
    @Column(nullable=false, length=3) private String currency;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=32) private PaymentStatus status;
    @Column(name="failure_reason", length=512) private String failureReason;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false) private Instant updatedAt;
    protected Payment() {}
    public Payment(String idempotencyKey, String payloadHash, String customerId, String subscriptionId,
                   BigDecimal amount, String currency) {
        this.id = UUID.randomUUID();
        this.idempotencyKey = idempotencyKey; this.payloadHash = payloadHash;
        this.customerId = customerId; this.subscriptionId = subscriptionId;
        this.amount = amount; this.currency = currency;
        this.status = PaymentStatus.CREATED;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS); this.updatedAt = this.createdAt;
    }
    public UUID getId(){return id;} public String getIdempotencyKey(){return idempotencyKey;}
    public String getPayloadHash(){return payloadHash;} public String getCustomerId(){return customerId;}
    public String getSubscriptionId(){return subscriptionId;} public BigDecimal getAmount(){return amount;}
    public String getCurrency(){return currency;} public PaymentStatus getStatus(){return status;}
    public String getFailureReason(){return failureReason;} public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}
}
