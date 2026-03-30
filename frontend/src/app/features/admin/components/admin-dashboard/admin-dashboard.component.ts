import {
    Component,
    OnInit,
    AfterViewInit,
    OnDestroy,
    ElementRef,
    ViewChild,
    signal
} from '@angular/core';
import { CommonModule } from '@angular/common';
import {
    AdminDashboardService,
    DashboardSummary,
    DashboardTrend,
    DashboardPending
} from '../../services/admin-dashboard.service';
import { Chart, registerables } from 'chart.js';

Chart.register(...registerables);

@Component({
    selector: 'app-admin-dashboard',
    standalone: true,
    imports: [CommonModule],
    templateUrl: './admin-dashboard.component.html',
    styleUrl: './admin-dashboard.component.css'
})
export class AdminDashboardComponent implements OnInit, AfterViewInit, OnDestroy {

    @ViewChild('trendChart') chartCanvas!: ElementRef<HTMLCanvasElement>;

    // ── State ────────────────────────────────────────────────────────────────
    summary = signal<DashboardSummary | null>(null);
    pending = signal<DashboardPending | null>(null);
    trends = signal<DashboardTrend[]>([]);

    loading = signal(true);
    chartLoading = signal(true);
    error = signal('');

    // ── Chart ────────────────────────────────────────────────────────────────
    private chartInstance: Chart | null = null;
    private trendsLoaded = false;
    private viewInitialized = false;

    constructor(private dashboardService: AdminDashboardService) {
        this.chartLoading.set(true);
    }

    ngOnInit(): void {
        this.loadAll();
    }

    ngAfterViewInit(): void {
        this.viewInitialized = true;
        if (this.trendsLoaded) {
            this.buildChart();
        }
    }

    ngOnDestroy(): void {
        this.chartInstance?.destroy();
    }

    loadAll(): void {
        this.loading.set(true);
        this.error.set('');

        let completed = 0;
        const checkDone = () => { if (++completed === 3) this.loading.set(false); };

        this.dashboardService.getSummary().subscribe({
            next: (data) => { this.summary.set(data); checkDone(); },
            error: () => { this.error.set('Failed to load financial summary.'); checkDone(); }
        });

        this.dashboardService.getPending().subscribe({
            next: (data) => { this.pending.set(data); checkDone(); },
            error: () => { this.error.set('Failed to load pending insights.'); checkDone(); }
        });

        this.dashboardService.getTrends().subscribe({
            next: (data) => {
                this.trends.set(data);
                this.trendsLoaded = true;
                checkDone();
                
                // If it's empty, we stop loading immediately so the "@else if empty" shows
                if (!data || data.length === 0) {
                    this.chartLoading.set(false);
                    return;
                }

                if (this.viewInitialized) {
                    setTimeout(() => {
                        this.chartLoading.set(false);
                        setTimeout(() => {
                            this.buildChart();
                        }, 50);
                    }, 300);
                } else {
                    this.chartLoading.set(false);
                }
            },
            error: () => { 
                this.error.set('Failed to load trend data.'); 
                checkDone(); 
                this.chartLoading.set(false); 
            }
        });
    }

    private buildChart(): void {
        const canvas = this.chartCanvas?.nativeElement || document.getElementById('trendChart') as HTMLCanvasElement;
        
        if (!canvas) {
            console.error('Canvas element #trendChart not found in DOM');
            this.chartLoading.set(false);
            return;
        }

        this.chartInstance?.destroy();

        const data = this.trends();
        if (data.length === 0) {
            this.chartLoading.set(false);
            return;
        }

        const labels   = data.map(d => d.month);
        const premiums = data.map(d => d.premium);
        const payouts  = data.map(d => d.payout);

        try {
            this.chartInstance = new Chart(canvas, {
            type: 'bar',
            data: {
                labels,
                datasets: [
                    {
                        label: 'Premiums Collected',
                        data: premiums,
                        backgroundColor: 'rgba(37, 99, 235, 0.7)',
                        borderColor: '#2563eb',
                        borderWidth: 1,
                        borderRadius: 6,
                        barThickness: 24
                    },
                    {
                        label: 'Claim Payouts',
                        data: payouts,
                        backgroundColor: 'rgba(220, 38, 38, 0.7)',
                        borderColor: '#dc2626',
                        borderWidth: 1,
                        borderRadius: 6,
                        barThickness: 24
                    }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                interaction: { mode: 'index', intersect: false },
                plugins: {
                    legend: {
                        position: 'top',
                        labels: {
                            font: { size: 12, weight: 'bold' },
                            color: '#374151',
                            usePointStyle: true,
                            pointStyleWidth: 10,
                            padding: 20
                        }
                    },
                    tooltip: {
                        backgroundColor: 'rgba(15,23,42,0.92)',
                        titleColor: '#e2e8f0',
                        bodyColor: '#cbd5e1',
                        borderColor: 'rgba(99,102,241,0.3)',
                        borderWidth: 1,
                        padding: 12,
                        callbacks: {
                            label: (ctx) =>
                                ` ${ctx.dataset.label}: ₹${(ctx.parsed.y as number).toLocaleString('en-IN')}`
                        }
                    }
                },
                scales: {
                    x: {
                        grid: { display: false },
                        ticks: { color: '#6b7280', font: { size: 11 } }
                    },
                    y: {
                        beginAtZero: true,
                        grid: { color: 'rgba(0,0,0,0.06)' },
                        ticks: {
                            color: '#6b7280',
                            font: { size: 11 },
                            callback: (val) => '₹' + Number(val).toLocaleString('en-IN')
                        }
                    }
                }
            }
            });
        } catch (e) {
            console.error('Chart.js initialization failed:', e);
        } finally {
            this.chartLoading.set(false);
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    formatCurrency(value: number | null | undefined): string {
        if (value == null) return '₹0';
        return '₹' + value.toLocaleString('en-IN', { maximumFractionDigits: 0 });
    }

    get netIsPositive(): boolean {
        return (this.summary()?.netAmount ?? 0) >= 0;
    }
}
