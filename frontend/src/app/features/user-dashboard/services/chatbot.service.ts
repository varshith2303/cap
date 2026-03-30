import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';

export interface ChatSession {
  age?: number | null;
  disease?: string | null;
  coverageType?: string | null;
  budget?: number | null;
}

export interface ChatResponse {
  reply: string;
}

@Injectable({
  providedIn: 'root'
})
export class ChatbotService {
  private readonly endpoint = `${environment.apiUrl}/chat/message`;

  constructor(private http: HttpClient) { }

  sendMessage(message: string): Observable<ChatResponse> {
    return this.http.post<ChatResponse>(this.endpoint, { message });
  }
}
