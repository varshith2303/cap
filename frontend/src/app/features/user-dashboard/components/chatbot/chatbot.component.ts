import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ChatbotService } from '../../services/chatbot.service';

type ChatRole = 'assistant' | 'user';

interface ChatMessage {
  role: ChatRole;
  text: string;
}

@Component({
  selector: 'app-chatbot',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './chatbot.component.html',
  styleUrl: './chatbot.component.css'
})
export class ChatbotComponent {
  input = '';
  sending = signal(false);
  error = signal('');


  messages = signal<ChatMessage[]>([
    {
      role: 'assistant',
      text: 'Hi! I am your Swasthraksha Virtual Assistant. I can help you find the best health policy, track your active claims, or answer payment-related questions. How can I assist you today?'
    }
  ]);

  constructor(private chatbotService: ChatbotService) { }

  sendMessage(): void {
    const userMessage = this.input.trim();
    if (!userMessage || this.sending()) {
      return;
    }

    this.error.set('');
    this.pushMessage('user', userMessage);
    this.input = '';
    this.sending.set(true);

    this.chatbotService.sendMessage(userMessage).subscribe({
      next: (response) => {
        this.pushMessage('assistant', response.reply || 'I could not generate a response.');
        this.sending.set(false);
      },
      error: (err) => {
        const backendMessage = err?.error?.message;
        this.error.set(backendMessage || 'Unable to connect to chatbot service.');
        this.pushMessage('assistant', 'Sorry, I could not process that. Please try again.');
        this.sending.set(false);
      }
    });
  }

  resetConversation(): void {
    this.error.set('');
    this.messages.set([
      {
        role: 'assistant',
        text: 'Conversation reset. Let\'s start again. What can I help you with regarding your policies, claims, or payments?'
      }
    ]);
  }

  private pushMessage(role: ChatRole, text: string): void {
    this.messages.update((list) => [...list, { role, text }]);
  }
}
