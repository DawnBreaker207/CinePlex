import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AccountSecurityApiService } from '@domain/auth/data-access/account-security.service';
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
  templateUrl: './reset-password.component.html',
})
export class ResetPasswordComponent {
  private readonly accountApi = inject(AccountSecurityApiService);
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
    this.accountApi
      .resetPassword(token, this.form.getRawValue().newPassword)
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
