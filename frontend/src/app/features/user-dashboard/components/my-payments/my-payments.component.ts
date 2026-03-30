import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { UserService, PaymentRecord } from '../../services/user.service';

@Component({
  selector: 'app-my-payments',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './my-payments.component.html',
})
export class MyPaymentsComponent implements OnInit {
  payments = signal<PaymentRecord[]>([]);
  loading = signal(false);
  error = signal('');

  constructor(private userService: UserService) {}

  ngOnInit(): void {
    this.loadPayments();
  }

  loadPayments(): void {
    this.loading.set(true);
    this.error.set('');
    
    this.userService.getMyPayments().subscribe({
      next: (data) => {
        this.payments.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        console.error(err);
        this.error.set('Failed to load your payment history.');
        this.loading.set(false);
      }
    });
  }

  getStatusStyle(status: string): string {
    switch (status) {
      case 'SUCCESS':
        return 'background: #dcfce7; color: #16a34a; border: 1px solid #bbf7d0;';
      case 'PENDING':
        return 'background: #fef9c3; color: #ca8a04; border: 1px solid #fef08a;';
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
