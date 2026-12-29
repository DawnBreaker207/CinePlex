import {
  afterRenderEffect,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzAvatarModule } from 'ng-zorro-antd/avatar';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzFloatButtonModule } from 'ng-zorro-antd/float-button';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { ChatboxService } from '@core/services/realtime/chatbox.service';
import { MarkdownComponent } from 'ngx-markdown';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

interface Message {
  content: string;
  sender: 'user' | 'bot';
  time: Date;
}

@Component({
  selector: 'app-chat',
  imports: [
    CommonModule,
    FormsModule,
    NzButtonModule,
    NzInputModule,
    NzAvatarModule,
    NzIconModule,
    NzFloatButtonModule,
    NzToolTipModule,
    MarkdownComponent,
    TranslatePipe,
  ],
  templateUrl: './chat.component.html',
  styleUrl: './chat.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChatComponent {
  private readonly chatboxService = inject(ChatboxService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private inFlight?: Subscription;

  scrollBottom = viewChild<ElementRef>('scrollBottom');

  isOpen = signal<boolean>(false);
  isTyping = signal<boolean>(false);
  inputValue = signal<string>('');
  messages = signal<Message[]>([
    {
      content: this.translate.instant('chat.welcome'),
      sender: 'bot',
      time: new Date(),
    },
  ]);

  constructor() {
    afterRenderEffect(() => {
      const msgs = this.messages();
      const open = this.isOpen();
      const typing = this.isTyping();
      if (open && (msgs.length > 0 || typing)) {
        this.scrollToBottom();
      }
    });
  }

  toggleChat(): void {
    this.isOpen.update((v) => !v);
  }

  cancelRequest(): void {
    if (this.inFlight) {
      this.inFlight.unsubscribe();
      this.inFlight = undefined;
    }
    this.isTyping.set(false);
  }

  clearChat(): void {
    this.cancelRequest();
    this.messages.set([
      {
        content: this.translate.instant('chat.welcome'),
        sender: 'bot',
        time: new Date(),
      },
    ]);
    this.chatboxService
      .clearConversation()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ error: () => undefined });
  }

  sendMessage(): void {
    const text = this.inputValue().trim();
    if (!text || this.isTyping()) return;

    this.messages.update((prev) => [
      ...prev,
      { content: text, sender: 'user', time: new Date() },
    ]);
    this.inputValue.set('');
    this.isTyping.set(true);

    this.inFlight = this.chatboxService
      .sendMessage(text)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.messages.update((prev) => [
            ...prev,
            { content: this.sanitizeMarkdown(res), sender: 'bot', time: new Date() },
          ]);
          this.isTyping.set(false);
          this.inFlight = undefined;
        },
        error: (err: unknown) => {
          this.messages.update((prev) => [
            ...prev,
            {
              content: this.mapChatError(err),
              sender: 'bot',
              time: new Date(),
            },
          ]);
          this.isTyping.set(false);
          this.inFlight = undefined;
        },
      });
  }

  scrollToBottom(): void {
    const el = this.scrollBottom()?.nativeElement;
    if (el) {
      el.scrollTop = el.scrollHeight;
    }
  }

  /** Strip Markdown image beacons (`![alt](url)`) and raw `<img`/`<script` tags from LLM output. */
  private sanitizeMarkdown(raw: string): string {
    if (!raw) return '';
    return raw
      .replace(/!\[[^\]]*\]\([^)]*\)/g, '[image blocked]')
      .replace(/<\s*(img|script|iframe)[^>]*>/gi, '')
      .replace(/<\/\s*(script|iframe)\s*>/gi, '');
  }

  private mapChatError(err: unknown): string {
    const status = err instanceof HttpErrorResponse ? err.status : 0;
    if (status === 401) return this.translate.instant('guard.authRequired.message');
    if (status === 403) return this.translate.instant('guard.accessDenied.message');
    if (status === 429) return 'Quá nhiều yêu cầu tới trợ lý AI. Vui lòng thử lại sau ít phút.';
    if (status === 504 || status === 503) return this.translate.instant('chat.busy');
    if (status >= 500) return 'Trợ lý AI đang gặp sự cố máy chủ. Vui lòng thử lại.';
    return this.translate.instant('chat.busy');
  }
}
