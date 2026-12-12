package com.paysplit.payment.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.payment.dto.PaymentAttemptResponse;
import com.paysplit.payment.dto.PaymentResponse;
import com.paysplit.payment.entity.PaymentStatus;
import com.paysplit.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Payments")
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @GetMapping
    @Operation(summary = "My payments to external accounts")
    public PageResponse<PaymentResponse> list(@RequestParam(required = false) PaymentStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(payments.list(CurrentUser.id(), status,
                Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), PaymentResponse::from);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One payment")
    public PaymentResponse get(@PathVariable UUID id) {
        return PaymentResponse.from(payments.get(CurrentUser.id(), id));
    }

    @GetMapping("/{id}/attempts")
    @Operation(summary = "Every call made to the provider for this payment")
    public List<PaymentAttemptResponse> attempts(@PathVariable UUID id) {
        return payments.attempts(CurrentUser.id(), id).stream().map(PaymentAttemptResponse::from).toList();
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "Retry a definitely failed payment", description = "Uses a new provider reference and reserves the funds again.")
    public PaymentResponse retry(@PathVariable UUID id) {
        return PaymentResponse.from(payments.retry(CurrentUser.id(), id));
    }
}
