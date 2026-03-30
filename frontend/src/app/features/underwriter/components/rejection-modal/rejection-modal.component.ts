import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Application } from '../../services/underwriter.service';

@Component({
  selector: 'app-rejection-modal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './rejection-modal.component.html'
})
export class RejectionModalComponent {
  @Input() isOpen = false;
  @Input() application: Application | null = null;
  @Output() close = new EventEmitter<void>();
  @Output() confirm = new EventEmitter<{ reason: string }>();

  rejectionReason = '';

  onClose() {
    this.rejectionReason = '';
    this.close.emit();
  }

  onConfirm() {
    if (this.rejectionReason.trim().length >= 10) {
      this.confirm.emit({ reason: this.rejectionReason.trim() });
      this.rejectionReason = '';
    }
  }
}
