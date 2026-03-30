import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface AppUser {
    id?: number;
    username: string;
    email: string;
    role?: string;
}

export interface Claim {
    id: number;
    claimNumber: string;
    claimAmount: number;
    approvedAmount: number;
    hospitalName: string;
    status: string;
    admissionDate: string;
    dischargeDate: string;
    claimReason: string;
    policyNumber?: string;
    claimantUsername?: string;
    claimantEmail?: string;
    reviewedBy?: AppUser | null;
    rejectionReason?: string;
}

export interface DetectedPattern {
    pattern: string;
    severity: string;
    detail: string;
    riskContribution: number;
    triggered: boolean;
}

export interface UnifiedClaimAnalysisResponse {
    claimNumber: string;
    finalDecision: string;
    fraudScore: number;
    riskLevel: string;
    explanation: string;
    detectedPatterns: DetectedPattern[];
    documentDiscrepancyFound: boolean;
    llmAnalysisAvailable: boolean;
    recommendedAction: string;
}

@Injectable({
    providedIn: 'root'
})
export class ClaimsOfficerService {
    private apiUrl = environment.apiUrl;

    constructor(private http: HttpClient) { }

    getAssignedClaims(): Observable<Claim[]> {
        return this.http.get<Claim[]>(`${this.apiUrl}/claims/assigned`);
    }

    verifyClaim(claimNumber: string, approve: boolean, rejectionReason?: string): Observable<string> {
        let params = new HttpParams().set('approve', approve.toString());
        if (!approve && rejectionReason) {
            params = params.set('rejectionReason', rejectionReason);
        }
        return this.http.post(`${this.apiUrl}/claims/${claimNumber}/verify`, null, {
            params,
            responseType: 'text'
        });
    }

    analyzeClaim(claimId: number): Observable<any> {
        return this.http.post(`${this.apiUrl}/claims/analyze/${claimId}`, {});
    }

    analyzeClaimDocuments(claimId: number): Observable<any> {
        return this.http.post(`${this.apiUrl}/claims/analyze-documents/${claimId}`, {});
    }

    analyzeClaimUnified(claimId: number): Observable<UnifiedClaimAnalysisResponse> {
        return this.http.post<UnifiedClaimAnalysisResponse>(`${this.apiUrl}/claims/unified-analyze/${claimId}`, {});
    }
}