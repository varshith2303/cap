import { Component, OnInit, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { ClaimsOfficerService, Claim, UnifiedClaimAnalysisResponse } from '../../services/claims-officer.service';
import { AuthService } from '../../../../services/auth.service';
import { DocumentItem, DocumentService } from '../../../../services/document.service';

@Component({
    selector: 'app-claims-officer',
    standalone: true,
    imports: [CommonModule, FormsModule],
    templateUrl: './claims-officer.component.html',
    styleUrl: './claims-officer.component.css'
})
export class ClaimsOfficerComponent implements OnInit {
    activeTab: 'pending' | 'all' = 'pending';
    userEmail = '';

    assignedClaims = signal<Claim[]>([]);
    isLoading = false;
    error = '';

    visibleDocuments: Record<number, boolean> = {};
    claimDocuments: Record<number, DocumentItem[]> = {};
    documentsLoading: Record<number, boolean> = {};
    documentsError: Record<number, string> = {};

    aiAnalysis: Record<number, any> = {};
    isAnalyzing: Record<number, boolean> = {};
    analysisError: Record<number, string> = {};

    docAnalysis: Record<number, any> = {};
    isAnalyzingDocs: Record<number, boolean> = {};
    docAnalysisError: Record<number, string> = {};

    unifiedAnalysis = signal<Record<number, UnifiedClaimAnalysisResponse>>({});
    isAnalyzingUnified = signal<Record<number, boolean>>({});
    unifiedAnalysisError = signal<Record<number, string>>({});

    // Rejection modal state
    showRejectionModal = false;
    pendingRejectClaim: Claim | null = null;
    rejectionReasonInput = '';
    rejectError = '';

    pendingClaims = computed(() =>
        this.assignedClaims().filter(c => c.status === 'PENDING')
    );

    constructor(
        private claimsOfficerService: ClaimsOfficerService,
        private authService: AuthService,
        private documentService: DocumentService,
        private router: Router
    ) { }

    ngOnInit(): void {
        this.userEmail = this.authService.getCurrentUser() || 'Officer';
        this.loadAssignedClaims();
    }

    loadAssignedClaims(): void {
        this.isLoading = true;
        this.error = '';
        this.claimsOfficerService.getAssignedClaims().subscribe({
            next: (data) => {
                this.assignedClaims.set(data);
                this.isLoading = false;
            },
            error: (err) => {
                this.error = 'Failed to load assigned claims.';
                this.isLoading = false;
            }
        });
    }

    setTab(tab: 'pending' | 'all'): void {
        this.activeTab = tab;
    }

    analyzeClaim(claim: Claim): void {
        this.isAnalyzing[claim.id] = true;
        this.analysisError[claim.id] = '';
        this.claimsOfficerService.analyzeClaim(claim.id).subscribe({
            next: (data) => {
                this.aiAnalysis[claim.id] = data;
                this.isAnalyzing[claim.id] = false;
            },
            error: (err) => {
                console.error(err);
                this.analysisError[claim.id] = 'AI Analysis failed. Please try again.';
                this.isAnalyzing[claim.id] = false;
            }
        });
    }

    analyzeClaimDocuments(claim: Claim): void {
        this.isAnalyzingDocs[claim.id] = true;
        this.docAnalysisError[claim.id] = '';
        this.claimsOfficerService.analyzeClaimDocuments(claim.id).subscribe({
            next: (data) => {
                this.docAnalysis[claim.id] = data;
                this.isAnalyzingDocs[claim.id] = false;
            },
            error: (err) => {
                console.error(err);
                this.docAnalysisError[claim.id] = 'Document analysis failed. Please try again.';
                this.isAnalyzingDocs[claim.id] = false;
            }
        });
    }

    analyzeClaimUnified(claim: Claim): void {
        this.isAnalyzingUnified.update(val => ({ ...val, [claim.id]: true }));
        this.unifiedAnalysisError.update(val => ({ ...val, [claim.id]: '' }));
        this.claimsOfficerService.analyzeClaimUnified(claim.id).subscribe({
            next: (data) => {
                this.unifiedAnalysis.update(val => ({ ...val, [claim.id]: data }));
                this.isAnalyzingUnified.update(val => ({ ...val, [claim.id]: false }));
            },
            error: (err) => {
                console.error(err);
                this.unifiedAnalysisError.update(val => ({ ...val, [claim.id]: 'Unified AI Analysis failed. Please try again.' }));
                this.isAnalyzingUnified.update(val => ({ ...val, [claim.id]: false }));
            }
        });
    }

    getRiskColor(riskLevel: string): string {
        switch (riskLevel?.toUpperCase()) {
            case 'HIGH': return '#dc2626'; // Red
            case 'MEDIUM': return '#d97706'; // Amber
            case 'LOW': return '#16a34a'; // Green
            default: return '#6b7280'; // Gray
        }
    }

    getScoreColor(score: number): string {
        if (score >= 70) return '#dc2626'; // Red
        if (score >= 40) return '#d97706'; // Amber
        return '#16a34a'; // Green
    }

    logout(): void {
        this.authService.logout();
        this.router.navigate(['/login']);
    }

    getStatusColor(status: string): string {
        const map: Record<string, string> = {
            'PENDING': 'background:#fefce8; color:#ca8a04; border:1px solid #fde68a;',
            'APPROVED': 'background:#ecfdf5; color:#059669; border:1px solid #a7f3d0;',
            'REJECTED': 'background:#fef2f2; color:#dc2626; border:1px solid #fecaca;',
        };
        return map[status] || 'background:#f9fafb; color:#6b7280; border:1px solid #e5e7eb;';
    }

    openRejectModal(claim: Claim): void {
        this.pendingRejectClaim = claim;
        this.rejectionReasonInput = '';
        this.rejectError = '';
        this.showRejectionModal = true;
    }

    cancelReject(): void {
        this.showRejectionModal = false;
        this.pendingRejectClaim = null;
        this.rejectionReasonInput = '';
    }

    confirmReject(): void {
        if (!this.pendingRejectClaim || !this.rejectionReasonInput.trim()) return;
        const claim = this.pendingRejectClaim;
        this.showRejectionModal = false;
        this.isLoading = true;
        this.claimsOfficerService.verifyClaim(claim.claimNumber, false, this.rejectionReasonInput.trim()).subscribe({
            next: () => {
                this.pendingRejectClaim = null;
                this.loadAssignedClaims();
            },
            error: () => {
                this.rejectError = 'Failed to reject claim. Please try again.';
                this.isLoading = false;
            }
        });
    }

    verifyClaim(claim: Claim, approve: boolean): void {
        if (!confirm(`Are you sure you want to approve claim ${claim.claimNumber}?`)) return;
        this.isLoading = true;
        this.claimsOfficerService.verifyClaim(claim.claimNumber, true).subscribe({
            next: () => {
                this.loadAssignedClaims();
            },
            error: () => {
                this.error = 'Failed to approve claim.';
                this.isLoading = false;
            }
        });
    }

    toggleDocuments(claimId: number): void {
        const isVisible = !!this.visibleDocuments[claimId];
        this.visibleDocuments[claimId] = !isVisible;

        if (!isVisible && !this.claimDocuments[claimId]) {
            this.loadDocuments(claimId);
        }
    }

    private loadDocuments(claimId: number): void {
        this.documentsLoading[claimId] = true;
        this.documentsError[claimId] = '';

        this.documentService.getClaimDocuments(claimId).subscribe({
            next: (docs) => {
                this.claimDocuments[claimId] = docs;
                this.documentsLoading[claimId] = false;
            },
            error: (err) => {
                this.documentsError[claimId] = err.error?.message || 'Failed to load documents';
                this.documentsLoading[claimId] = false;
            }
        });
    }

    downloadDocument(doc: DocumentItem): void {
        this.documentService.downloadDocument(doc.id).subscribe({
            next: (blob) => {
                const blobUrl = URL.createObjectURL(blob);
                const anchor = document.createElement('a');
                anchor.href = blobUrl;
                anchor.download = doc.fileName || `document-${doc.id}`;
                anchor.click();
                URL.revokeObjectURL(blobUrl);
            },
            error: () => {
                alert('Failed to download document. Please try again.');
            }
        });
    }
}
