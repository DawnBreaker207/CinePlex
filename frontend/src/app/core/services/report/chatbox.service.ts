import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { ApiRes } from '@core/models/common.model';
import { catchError, map, Observable, throwError } from 'rxjs';

@Injectable({
  providedIn: 'root',
})
export class ChatboxService {
  private readonly http = inject(HttpClient);
  private get URL(): string {
    return `${getRuntimeConfig().apiUrl}/ai`;
  }

  sendMessage(message: string, conversationId?: string): Observable<string> {
    const body = conversationId ? { message, conversationId } : { message };
    return this.http.post<ApiRes<string>>(`${this.URL}/chat`, body).pipe(
      map((res) => res.data),
      catchError(this.handleError<string>()),
    );
  }

  clearConversation(conversationId?: string): Observable<void> {
    const params = conversationId ? { conversationId } : undefined;
    return this.http
      .delete<ApiRes<string>>(`${this.URL}/chat`, { params })
      .pipe(
        map(() => undefined),
        catchError(this.handleError<void>()),
      );
  }

  private handleError<T>() {
    return (error: unknown): Observable<T> => throwError(() => error);
  }
}
