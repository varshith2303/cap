import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface DashboardSummary {
    totalPremium: number;
    totalPayout: number;
    netAmount: number;
}

export interface DashboardTrend {
    month: string;
    premium: number;
    payout: number;
}

export interface DashboardPending {
    pendingAmount: number;
    pendingClaimsCount: number;
}

@Injectable({
    providedIn: 'root'
})
export class AdminDashboardService {
    private readonly baseUrl = `${environment.apiUrl}/api/admin/dashboard`;

    constructor(private http: HttpClient) {}

    /** GET /api/admin/dashboard/summary */
    getSummary(): Observable<DashboardSummary> {
        return this.http.get<DashboardSummary>(`${this.baseUrl}/summary`);
    }

    /** GET /api/admin/dashboard/trends */
    getTrends(): Observable<DashboardTrend[]> {
        return this.http.get<DashboardTrend[]>(`${this.baseUrl}/trends`);
    }

    /** GET /api/admin/dashboard/pending */
    getPending(): Observable<DashboardPending> {
        return this.http.get<DashboardPending>(`${this.baseUrl}/pending`);
    }
}
