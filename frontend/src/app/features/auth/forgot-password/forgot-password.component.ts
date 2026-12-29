import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzAlertModule } from 'ng-zorro-antd/alert';

@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, RouterLink, NzButtonModule, NzFormModule, NzInputModule, NzAlertModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="relative min-h-[calc(100vh-4rem)] w-full overflow-hidden bg-[var(--color-bg)] text-[var(--color-surface)] flex items-center">
      <div class="pointer-events-none absolute inset-0" aria-hidden="true">
        <div class="absolute inset-y-0 left-0 w-full lg:w-[66%] overflow-hidden bg-[#0a0a0c]">
          <img [src]="heroBackdrop()" alt="" class="h-full w-full object-cover object-center" />
          <div class="absolute inset-0 bg-gradient-to-t from-[#0a0a0c]/88 via-[#0a0a0c]/35 to-transparent"></div>
          <div class="hidden lg:block absolute inset-y-0 left-0 w-[68%] bg-gradient-to-r from-[#0a0a0c]/75 via-[#0a0a0c]/40 to-transparent"></div>
          <div
            class="hidden lg:block absolute inset-0"
            style="background: linear-gradient(90deg, transparent 0%, transparent 50%, color-mix(in srgb, var(--color-bg) 45%, transparent) 74%, var(--color-bg) 100%);"
          ></div>
          <div class="lg:hidden absolute inset-0 bg-[var(--color-bg)]/88 backdrop-blur-[2px]"></div>
        </div>
      </div>

      <div class="relative z-10 mx-auto w-full max-w-7xl px-4 sm:px-6 lg:px-8 py-12 sm:py-16">
        <div class="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-12 items-center">
          <div class="hidden lg:block lg:col-span-6 xl:col-span-7 space-y-5 pr-8">
            <span class="inline-flex items-center gap-2 rounded-full bg-black/45 backdrop-blur-sm px-3.5 py-1 text-xs font-semibold text-white">
              <span class="w-1.5 h-1.5 rounded-full bg-[#fb7185]" aria-hidden="true"></span>
              CinePlex Cinema
            </span>
            <h1 class="text-4xl xl:text-5xl font-extrabold leading-[1.1] tracking-[-0.03em] text-white m-0 drop-shadow-[0_2px_18px_rgba(0,0,0,0.65)]">
              Khôi phục tài khoản<br />
              <span class="text-[#fb7185]">nhanh chóng & bảo mật.</span>
            </h1>
            <p class="text-base text-white/90 leading-relaxed max-w-md m-0 drop-shadow-[0_2px_12px_rgba(0,0,0,0.65)]">
              Nhập địa chỉ email đã đăng ký với CinePlex để nhận liên kết đặt lại mật khẩu an toàn.
            </p>
          </div>

          <div class="lg:col-span-6 xl:col-span-5 w-full max-w-[440px] mx-auto lg:ml-auto lg:mr-0">
            <div class="mb-7">
              <h2 class="text-3xl font-extrabold text-[var(--color-surface)] mb-2 tracking-[-0.03em] m-0">
                Quên mật khẩu
              </h2>
              <p class="text-sm text-[var(--color-text-secondary)] leading-relaxed m-0">
                Chúng tôi sẽ gửi liên kết đặt lại mật khẩu tới email của bạn.
              </p>
            </div>

            @if (submitted()) {
              <nz-alert
                nzType="success"
                nzShowIcon
                class="mb-6 rounded-xl"
                nzMessage="Đã tiếp nhận yêu cầu"
                nzDescription="Nếu email tồn tại trong hệ thống, liên kết đặt lại mật khẩu đã được gửi tới hộp thư của bạn."
              />
              <a
                routerLink="/login"
                class="w-full inline-flex items-center justify-center h-12 rounded-full bg-primary hover:bg-primary-dark text-[var(--color-on-primary)] font-semibold text-sm transition-colors"
              >
                Quay lại đăng nhập
              </a>
            } @else {
              <form nz-form [formGroup]="form" (ngSubmit)="submit()" nzLayout="vertical">
                <nz-form-item class="mb-6">
                  <nz-form-label nzRequired>Email đã đăng ký</nz-form-label>
                  <nz-form-control nzErrorTip="Vui lòng nhập email hợp lệ">
                    <nz-input-group nzPrefixIcon="mail" nzSize="large">
                      <input
                        nz-input
                        type="email"
                        autocomplete="email"
                        formControlName="email"
                        placeholder="you@example.com"
                      />
                    </nz-input-group>
                  </nz-form-control>
                </nz-form-item>
                <button
                  nz-button
                  nzType="primary"
                  nzBlock
                  nzSize="large"
                  class="font-semibold h-12 text-sm rounded-full mb-5"
                  [nzLoading]="loading()"
                  [disabled]="form.invalid"
                >
                  Gửi liên kết đặt lại mật khẩu
                </button>
              </form>
              <div class="text-center text-sm text-[var(--color-text-secondary)]">
                Đã nhớ mật khẩu?
                <a routerLink="/login" class="font-semibold text-primary hover:underline ml-1">
                  Đăng nhập ngay
                </a>
              </div>
            }
          </div>
        </div>
      </div>
    </section>
  `,
})
export class ForgotPasswordComponent {
  private readonly http = inject(HttpClient);
  private readonly movieStore = inject(MovieStore);
  readonly heroBackdrop = computed(() => {
    const first = this.movieStore.movies().find((m) => Boolean(m.backdrop || m.poster));
    return first?.backdrop || first?.poster || 'https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg';
  });
  readonly loading = signal(false);
  readonly submitted = signal(false);
  readonly form = new FormGroup({
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
  });

  submit(): void {
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    const email = this.form.getRawValue().email.trim();
    this.http
      .post(`${getRuntimeConfig().apiUrl}/auth/forgot-password`, null, { params: { email } })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.submitted.set(true);
        },
        error: () => {
          this.loading.set(false);
          this.submitted.set(true);
        },
      });
  }
}
