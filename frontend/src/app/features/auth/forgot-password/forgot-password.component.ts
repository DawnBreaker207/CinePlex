import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AccountSecurityApiService } from '@domain/auth/data-access/account-security.service';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzAlertModule } from 'ng-zorro-antd/alert';

@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, RouterLink, NzButtonModule, NzFormModule, NzInputModule, NzAlertModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './forgot-password.component.html',
})
export class ForgotPasswordComponent {
  private readonly accountApi = inject(AccountSecurityApiService);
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
    this.accountApi
      .forgotPassword(email)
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
