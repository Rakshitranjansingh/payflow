package com.rakshit.payflow.api;
import com.rakshit.payflow.domain.Payment;
import com.rakshit.payflow.domain.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import java.math.BigDecimal; import java.time.Instant; import java.util.List; import java.util.UUID;
@RestController
@Validated
@RequestMapping("/payments")
public class PaymentController {
    private final PaymentService service;
    public PaymentController(PaymentService service) { this.service = service; }
    public record CreatePaymentRequest(
            @NotBlank String customerId,
            @NotBlank String subscriptionId,
            @NotNull @DecimalMin(value="0.01") BigDecimal amount,
            @NotBlank @Pattern(regexp="[A-Za-z]{3}") String currency) {}
    public record PaymentResponse(UUID id, String customerId, String subscriptionId, BigDecimal amount,
                                  String currency, String status, String failureReason,
                                  Instant createdAt, Instant updatedAt) {
        static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getCustomerId(), p.getSubscriptionId(), p.getAmount(),
                    p.getCurrency(), p.getStatus().name(), p.getFailureReason(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }
    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max=128) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest req) {
        var result = service.create(idempotencyKey, new PaymentService.CreateCommand(
                req.customerId(), req.subscriptionId(), req.amount(), req.currency()));
        // 202: accepted and durably saved; processing happens asynchronously (Phase 2).
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(PaymentResponse.from(result.payment()));
    }
    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable UUID id) { return PaymentResponse.from(service.get(id)); }
    @GetMapping
    public List<PaymentResponse> list(@RequestParam String customerId) {
        return service.listForCustomer(customerId).stream().map(PaymentResponse::from).toList();
    }
}
