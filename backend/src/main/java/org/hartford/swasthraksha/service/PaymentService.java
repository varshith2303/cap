package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.model.*;
import org.hartford.swasthraksha.dto.PaymentResponse;
import org.hartford.swasthraksha.repository.PaymentRepository;
import org.hartford.swasthraksha.repository.PolicyAssignmentRepository;
import org.hartford.swasthraksha.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PolicyAssignmentRepository policyAssignmentRepository;

    @Transactional
    public Payment processPolicyPayment(Long userId, Long policyId, String paymentMethod) {
        Users user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with ID: " + userId));
        
        PolicyAssignment policy = policyAssignmentRepository.findById(policyId)
                .orElseThrow(() -> new IllegalArgumentException("Policy not found with ID: " + policyId));

        Payment payment = new Payment();
        payment.setUser(user);
        payment.setPolicy(policy);
        payment.setAmount(policy.getPremiumAmount());
        payment.setPaymentType(PaymentType.PREMIUM_PAYMENT);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setPaymentMethod(paymentMethod != null ? paymentMethod : "UPI");
        payment.setReferenceNumber("PAY-PR-" + System.currentTimeMillis());
        payment.setRemarks("Policy premium payment successful");
        
        return paymentRepository.save(payment);
    }

    @Transactional
    public Payment createClaimPayout(Claim claim) {
        // Ensure payout is only for APPROVED claims
        if (claim.getStatus() != ClaimStatus.APPROVED) {
            throw new IllegalStateException("Cannot create payout for a claim that is not APPROVED.");
        }

        // Check for duplicate payouts
        boolean payoutExists = paymentRepository.existsByClaimAndPaymentType(claim, PaymentType.CLAIM_PAYOUT);
        if (payoutExists) {
            throw new IllegalStateException("A payout already exists for this claim.");
        }

        Payment payment = new Payment();
        payment.setUser(claim.getClaimant());
        payment.setPolicy(claim.getPolicy());
        payment.setClaim(claim);
        payment.setAmount(claim.getApprovedAmount());
        payment.setPaymentType(PaymentType.CLAIM_PAYOUT);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setPaymentMethod("SYSTEM");
        payment.setReferenceNumber("PAY-CL-" + System.currentTimeMillis());
        payment.setRemarks("Claim approved, awaiting payout");

        return paymentRepository.save(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getMyPayments(String email) {
        Users user = userRepository.findByEmail(email);
        if (user == null) {
            throw new IllegalArgumentException("User not found: " + email);
        }

        List<Payment> payments = paymentRepository.findByUser_Id(user.getId());

        return payments.stream()
                .sorted(Comparator.comparing(Payment::getPaymentDate).reversed())
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getAllPayments() {
        return paymentRepository.findAllByOrderByPaymentDateDesc().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public PaymentResponse processAdminPayout(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found with ID: " + paymentId));

        if (payment.getPaymentType() != PaymentType.CLAIM_PAYOUT) {
            throw new IllegalStateException("Only claim payouts can be processed manually.");
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException("Payment is already processed.");
        }

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setRemarks("Payout processed successfully by admin");

        return mapToResponse(paymentRepository.save(payment));
    }

    private PaymentResponse mapToResponse(Payment p) {
        PaymentResponse r = new PaymentResponse();
        r.setId(p.getId());
        r.setAmount(p.getAmount());
        if (p.getPaymentType() != null) r.setPaymentType(p.getPaymentType().toString());
        r.setPaymentMethod(p.getPaymentMethod());
        if (p.getStatus() != null) r.setStatus(p.getStatus().toString());
        r.setReferenceNumber(p.getReferenceNumber());
        r.setRemarks(p.getRemarks());
        r.setPaymentDate(p.getPaymentDate());
        
        if (p.getPolicy() != null && p.getPolicy().getApplication() != null && p.getPolicy().getApplication().getPolicy() != null) {
            r.setPolicyName(p.getPolicy().getApplication().getPolicy().getPolicyName());
        } else {
            r.setPolicyName("N/A");
        }
        
        return r;
    }
}
