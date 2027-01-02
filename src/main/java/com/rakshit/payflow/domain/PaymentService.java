package com.rakshit.payflow.domain;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal; import java.nio.charset.StandardCharsets;
import java.security.MessageDigest; import java.security.NoSuchAlgorithmException;
import java.util.HexFormat; import java.util.List; import java.util.UUID;
@Service
public class PaymentService {
    private final PaymentRepository repository;
    private final OutboxRepository outbox;
    public PaymentService(PaymentRepository repository, OutboxRepository outbox) {
        this.repository = repository; this.outbox = outbox;
    }
    public record CreateCommand(String customerId, String subscriptionId, BigDecimal amount, String currency) {}
    public record CreateResult(Payment payment, boolean replayed) {}
    public static class IdempotencyConflictException extends RuntimeException {
        public IdempotencyConflictException(String key) {
            super("Idempotency-Key '" + key + "' was already used with a different payload");
        }
    }
    @Transactional
    public CreateResult create(String idempotencyKey, CreateCommand cmd) {
        String hash = payloadHash(cmd);
        var existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) return replayOrConflict(existing.get(), hash, idempotencyKey);
        Payment payment = new Payment(idempotencyKey, hash, cmd.customerId(), cmd.subscriptionId(),
                cmd.amount(), cmd.currency().toUpperCase());
        try {
            Payment saved = repository.saveAndFlush(payment);
            // Same transaction as the payment row: both commit or both roll back.
            // The relay publishes this to Kafka later (transactional outbox).
            outbox.save(new OutboxEvent(saved.getId(), "PaymentCreated", payloadJson(saved)));
            return new CreateResult(saved, false);
        } catch (DataIntegrityViolationException e) {
            // Concurrent retry won the race; the unique constraint is the arbiter.
            Payment winner = repository.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> e);
            return replayOrConflict(winner, hash, idempotencyKey);
        }
    }
    private static String payloadJson(Payment p) {
        return "{\"eventType\":\"PaymentCreated\",\"paymentId\":\"" + p.getId()
            + "\",\"customerId\":\"" + p.getCustomerId()
            + "\",\"subscriptionId\":\"" + p.getSubscriptionId()
            + "\",\"amount\":" + p.getAmount().toPlainString()
            + ",\"currency\":\"" + p.getCurrency() + "\"}";
    }
    private CreateResult replayOrConflict(Payment existing, String hash, String key) {
        if (!existing.getPayloadHash().equals(hash)) throw new IdempotencyConflictException(key);
        return new CreateResult(existing, true);
    }
    @Transactional(readOnly = true)
    public Payment get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }
    @Transactional(readOnly = true)
    public List<Payment> listForCustomer(String customerId) {
        return repository.findByCustomerIdOrderByCreatedAtDesc(customerId);
    }
    static String payloadHash(CreateCommand cmd) {
        String canonical = cmd.customerId() + "|" + cmd.subscriptionId() + "|"
                + cmd.amount().stripTrailingZeros().toPlainString() + "|" + cmd.currency().toUpperCase();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public static class PaymentNotFoundException extends RuntimeException {
        public PaymentNotFoundException(UUID id) { super("Payment not found: " + id); }
    }
}
