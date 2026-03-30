package org.hartford.swasthraksha.controller;

import org.hartford.swasthraksha.dto.ApplicationRequest;
import org.hartford.swasthraksha.dto.UnderwriterDecisionRequest;
import org.hartford.swasthraksha.model.Application;
import org.hartford.swasthraksha.model.PolicyMember;
import org.hartford.swasthraksha.service.ApplicationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/applications")
public class ApplicationController {

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @Autowired
    private org.hartford.swasthraksha.service.DocumentService documentService;

    @Autowired
    private org.hartford.swasthraksha.service.AIUnderwritingService aiUnderwritingService;

    @Autowired
    private org.hartford.swasthraksha.repository.ApplicationRepository applicationRepository;

    // ── Applicant endpoints ────────────────────────────────────────────────────

    /** Applicant: submit a new insurance application */
    @PreAuthorize("hasRole('APPLICANT')")
    @PostMapping
    public ResponseEntity<Application> apply(@RequestBody ApplicationRequest a, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(applicationService.apply(a, auth.getName()));
    }

    @PreAuthorize("hasRole('APPLICANT')")
    @PostMapping(value = "/submit-with-review", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Application> applyWithReview(
            @RequestPart("application") String applicationJson,
            @RequestPart(value = "document", required = false) org.springframework.web.multipart.MultipartFile document,
            Authentication auth) {
        
        try {
            ApplicationRequest req = objectMapper.readValue(applicationJson, ApplicationRequest.class);
            Application app = applicationService.apply(req, auth.getName());

            org.hartford.swasthraksha.dto.ExtractedMedicalData extracted;

            if (document != null && !document.isEmpty()) {
                documentService.uploadForApplication(app.getApplicationNumber(), org.hartford.swasthraksha.model.DocumentType.MEDICAL_REPORT, document, auth.getName());
                
                extracted = aiUnderwritingService.extractMedicalData(document);
            } else {
                extracted = new org.hartford.swasthraksha.dto.ExtractedMedicalData();
                extracted.setRawExtractionSummary("NO MEDICAL DOCUMENT PROVIDED. Applicant failed to upload any medical records. Flag this application explicitly to request the necessary documents.");
                
                // Explicitly stop auto-approval if documents are missing
                app.setStatus(org.hartford.swasthraksha.model.ApplicationStatus.UNDER_REVIEW);
            }

            org.hartford.swasthraksha.dto.UnderwritingAiResult result = aiUnderwritingService.analyzeApplication(app, extracted);
            
            app.setAiFlagged(result.isAiFlagged());
            app.setAiRemarks(result.getAiRemarks());
            app.setSystemRecommendation(result.getSystemRecommendation());
            
            // Fallback: If AI flags an auto-approved application, revert to UNDER_REVIEW for manual check
            if (result.isAiFlagged() && app.getStatus() == org.hartford.swasthraksha.model.ApplicationStatus.WAITING_CUSTOMER_ACCEPTANCE) {
                app.setStatus(org.hartford.swasthraksha.model.ApplicationStatus.UNDER_REVIEW);
            }
            
            app = applicationRepository.save(app);

            return ResponseEntity.status(HttpStatus.CREATED).body(app);
            
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    /** Applicant: get own applications */
    @PreAuthorize("hasRole('APPLICANT')")
    @GetMapping("/myapplications")
    public ResponseEntity<List<Application>> getMyApplications(Authentication auth) {
        return ResponseEntity.ok(applicationService.getApplicationsByEmail(auth.getName()));
    }

    @PreAuthorize("hasRole('APPLICANT')")
    @PatchMapping("/{applicationNumber}/accept")
    public ResponseEntity<Application> acceptApplication(@PathVariable String applicationNumber, Authentication auth) {
        return ResponseEntity.ok(applicationService.acceptApplication(applicationNumber, auth.getName()));
    }

    @PreAuthorize("hasRole('APPLICANT')")
    @PatchMapping("/{id}/decline")
    public ResponseEntity<Application> declineApplication(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(applicationService.declineApplication(id, auth.getName()));
    }

    // ── Underwriter endpoints (assigned only) ─────────────────────────────────

    /** Underwriter: get all SUBMITTED applications (pre-assignment) */
    @PreAuthorize("hasRole('UNDERWRITER')")
    @GetMapping("/pending")
    public ResponseEntity<List<Application>> getPendingApplications(Authentication auth) {
        return ResponseEntity.ok(applicationService.getPendingApplications(auth.getName()));
    }

   
    @PreAuthorize("hasRole('UNDERWRITER')")
    @GetMapping("/assigned")
    public ResponseEntity<List<Application>> getAssignedApplications(Authentication auth) {
        return ResponseEntity.ok(applicationService.getAssignedApplications(auth.getName()));
    }

    @PreAuthorize("hasRole('UNDERWRITER')")
    @PatchMapping("/{id}")
    public ResponseEntity<Application> updateApplicationStatus(@PathVariable Long id,
            @RequestBody UnderwriterDecisionRequest request,
            Authentication auth) {
        return ResponseEntity.ok(applicationService.updateApplicationStatus(id, request.getStatus(),
                request.getFinalPremium(), request.getRejectionReason(), auth.getName()));
    }

    
    @PreAuthorize("hasRole('admin')")
    @GetMapping
    public ResponseEntity<List<Application>> getAllApplications() {
        return ResponseEntity.ok(applicationService.getAllApplications());
    }

   
    @PreAuthorize("hasRole('admin')")
    @PatchMapping("/{id}/assign")
    public ResponseEntity<Application> assignToUnderwriter(@PathVariable Long id,
            @RequestParam String underwriterEmail,
            Authentication auth) {
        return ResponseEntity.ok(applicationService.assignToUnderwriter(id, underwriterEmail, auth.getName()));
    }

    

   
    @PreAuthorize("hasRole('UNDERWRITER') or hasRole('admin')")
    @GetMapping("/{id}/members")
    public ResponseEntity<List<PolicyMember>> getApplicationMembers(@PathVariable Long id) {
        return ResponseEntity.ok(applicationService.getMembersForApplication(id));
    }
}
//remove all comments from this file