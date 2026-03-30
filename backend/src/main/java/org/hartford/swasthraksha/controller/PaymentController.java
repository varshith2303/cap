package org.hartford.swasthraksha.controller;

import org.hartford.swasthraksha.dto.PaymentResponse;
import org.hartford.swasthraksha.service.PaymentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    @Autowired
    private PaymentService paymentService;

    @GetMapping("/my-payments")
    public ResponseEntity<List<PaymentResponse>> getMyPayments(Authentication authentication) {
        String email = authentication.getName();
        List<PaymentResponse> myPayments = paymentService.getMyPayments(email);
        return ResponseEntity.ok(myPayments);
    }

    @GetMapping("/all")
    public ResponseEntity<List<PaymentResponse>> getAllPayments() {
        List<PaymentResponse> allPayments = paymentService.getAllPayments();
        return ResponseEntity.ok(allPayments);
    }

    @PatchMapping("/{paymentId}/process")
    public ResponseEntity<PaymentResponse> processAdminPayout(@PathVariable Long paymentId) {
        PaymentResponse processedPayment = paymentService.processAdminPayout(paymentId);
        return ResponseEntity.ok(processedPayment);
    }
}
