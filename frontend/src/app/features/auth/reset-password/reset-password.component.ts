import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { getRuntimeConfig } from '@core/config/runtime-config';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzAlertModule } from 'ng-zorro-antd/alert';

function passwordsMatch(group: AbstractControl): ValidationErrors | null {
  const p1 = group.get('newPassword')?.value;
  const p2 = group.get('confirmPassword')?.value;
  return p1 && p2 && p1 !== p2 ? { match: true } : null;
}

@Component({
  selector: 'app-reset-password',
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
              Tạo mật khẩu mới<br />
              <span class="text-[#fb7185]">an toàn cho tài khoản.</span>
            </h1>
            <p class="text-base text-white/90 leading-relaxed max-w-md m-0 drop-shadow-[0_2px_12px_rgba(0,0,0,0.65)]">
              Chọn mật khẩu tối thiểu 8 ký tự để bảo vệ vé xem phim và thông tin cá nhân của bạn.
            </p>
          </div>

          <div class="lg:col-span-6 xl:col-span-5 w-full max-w-[440px] mx-auto lg:ml-auto lg:mr-0">
            <div class="mb-7">
              <h2 class="text-3xl font-extrabold text-[var(--color-surface)] mb-2 tracking-[-0.03em] m-0">
                Đặt lại mật khẩu
              </h2>
              <p class="text-sm text-[var(--color-text-secondary)] leading-relaxed m-0">
                Nhập mật khẩu mới tối thiểu 8 ký tự để hoàn tất.
              </p>
            </div>

            @if (done()) {
              <nz-alert
                nzType="success"
                nzShowIcon
                class="mb-6 rounded-xl"
                nzMessage="Đổi mật khẩu thành công"
                nzDescription="Bạn có thể đăng nhập lại bằng mật khẩu mới."
              />
              <a
                routerLink="/login"
                class="w-full inline-flex items-center justify-center h-12 rounded-full bg-primary hover:bg-primary-dark text-[var(--color-on-primary)] font-semibold text-sm transition-colors"
              >
                Đăng nhập ngay
              </a>
            } @else {
              @if (error()) {
                <nz-alert class="mb-5 rounded-xl" nzType="error" nzShowIcon [nzMessage]="error()!" />
              }
              <form nz-form [formGroup]="form" (ngSubmit)="submit()" nzLayout="vertical">
                <nz-form-item class="mb-4">
                  <nz-form-label nzRequired>Mật khẩu mới (tối thiểu 8 ký tự)</nz-form-label>
                  <nz-form-control nzErrorTip="Mật khẩu phải từ 8 ký tự trở lên">
                    <nz-input-group nzPrefixIcon="lock" nzSize="large">
                      <input nz-input type="password" autocomplete="new-password" formControlName="newPassword" placeholder="Nhập mật khẩu mới" />
                    </nz-input-group>
                  </nz-form-control>
                </nz-form-item>
                <nz-form-item class="mb-6">
                  <nz-form-label nzRequired>Xác nhận mật khẩu</nz-form-label>
                  <nz-form-control>
                    <nz-input-group nzPrefixIcon="lock" nzSize="large">
                      <input
                        nz-input
                        type="password"
                        autocomplete="new-password"
                        formControlName="confirmPassword"
                        placeholder="Nhập lại mật khẩu mới"
                        [attr.aria-describedby]="form.errors?.['match'] && form.get('confirmPassword')?.touched ? 'confirm-password-error' : null"
                      />
                    </nz-input-group>
                  </nz-form-control>
                  @if (form.errors?.['match'] && form.get('confirmPassword')?.touched) {
                    <span id="confirm-password-error" role="alert" class="text-xs text-danger mt-1 block">Mật khẩu xác nhận không khớp.</span>
                  }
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
                  Cập nhật mật khẩu
                </button>
              </form>
              <div class="text-center text-sm text-[var(--color-text-secondary)]">
                <a routerLink="/login" class="font-semibold text-primary hover:underline">
                  Quay lại đăng nhập
                </a>
              </div>
            }
          </div>
        </div>
      </div>
    </section>
  `,
})
export class ResetPasswordComponent {
  private readonly http = inject(HttpClient);
  private readonly route = inject(ActivatedRoute);
  private readonly movieStore = inject(MovieStore);
  readonly heroBackdrop = computed(() => {
    const first = this.movieStore.movies().find((m) => Boolean(m.backdrop || m.poster));
    return first?.backdrop || first?.poster || 'https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg';
  });
  readonly loading = signal(false);
  readonly done = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = new FormGroup(
    {
      newPassword: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.minLength(8)] }),
      confirmPassword: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    },
    { validators: passwordsMatch },
  );

  submit(): void {
    const token = this.route.snapshot.queryParamMap.get('token') ?? '';
    if (!token) {
      this.error.set('Liên kết đặt lại mật khẩu không hợp lệ.');
      return;
    }
    if (this.form.invalid || this.loading()) return;
    this.loading.set(true);
    this.error.set(null);
    this.http
      .post(`${getRuntimeConfig().apiUrl}/auth/reset-password`, {
        token,
        newPassword: this.form.getRawValue().newPassword,
      })
      .subscribe({
        next: () => {
          this.loading.set(false);
          this.done.set(true);
        },
        error: () => {
          this.loading.set(false);
          this.error.set('Liên kết đã hết hạn hoặc không hợp lệ.');
        },
      });
  }
}
