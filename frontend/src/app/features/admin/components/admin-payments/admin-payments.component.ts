import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, PaymentRecord } from '../../services/admin.service';

@Component({
  selector: 'app-admin-payments',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-payments.component.html',
})
export class AdminPaymentsComponent implements OnInit {
  payments = signal<PaymentRecord[]>([]);
  loading = signal(false);
  error = signal('');
  success = signal('');
  
  processingIds = signal<number[]>([]);
  statusFilter = signal<string>('ALL'); // ALL, PENDING, SUCCESS

  constructor(private adminService: AdminService) {}

  ngOnInit(): void {
    this.loadPayments();
  }

  loadPayments(): void {
    this.loading.set(true);
    this.error.set('');
    
    this.adminService.getAllPayments().subscribe({
      next: (data) => {
        this.payments.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        console.error(err);
        this.error.set('Failed to load payment history ledger.');
        this.loading.set(false);
      }
    });
  }
  
  get filteredPayments() {
      if (this.statusFilter() === 'ALL') return this.payments();
      return this.payments().filter(p => p.status === this.statusFilter());
  }

  processPayout(paymentId: number) {
      if (!confirm('Are you sure you want to authorize and release this payout?')) return;
      
      this.processingIds.update(ids => [...ids, paymentId]);
      this.error.set('');
      this.success.set('');
      
      this.adminService.processPayment(paymentId).subscribe({
          next: () => {
              this.success.set(`Payout ID ${paymentId} successfully processed!`);
              this.loadPayments();
              this.processingIds.update(ids => ids.filter(id => id !== paymentId));
          },
          error: (err) => {
              this.error.set(err.error?.message || 'Failed to process payout.');
              this.processingIds.update(ids => ids.filter(id => id !== paymentId));
          }
      });
  }

  getStatusStyle(status: string): string {
    switch (status) {
      case 'SUCCESS':
        return 'background: #dcfce7; color: #16a34a; border: 1px solid #bbf7d0;';
      case 'PENDING':
        return 'background: #fef9c3; color: #ca8a04; border: 1px solid #fde047; font-weight: 800;';
      case 'FAILED':
        return 'background: #fee2e2; color: #dc2626; border: 1px solid #fecaca;';
      default:
        return 'background: #f3f4f6; color: #4b5563; border: 1px solid #e5e7eb;';
    }
  }

  getTypeLabel(type: string): { label: string, icon: string, color: string } {
    if (type === 'PREMIUM_PAYMENT') {
        return { label: 'Policy Premium', icon: 'fa-shield-heart', color: '#4f46e5' };
    }
    if (type === 'CLAIM_PAYOUT') {
        return { label: 'Claim Payout', icon: 'fa-hand-holding-dollar', color: '#059669' };
    }
    return { label: 'Transaction', icon: 'fa-money-bill-transfer', color: '#6b7280' };
  }
}
