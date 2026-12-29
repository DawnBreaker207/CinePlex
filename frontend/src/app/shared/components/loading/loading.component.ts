import {
  ChangeDetectorRef,
  Component,
  computed,
  effect,
  inject,
  input,
  ChangeDetectionStrategy,
} from '@angular/core';
import { LoadingService } from '@core/services/loading/loading.service';
import { SpinnerComponent } from '@shared/components/spinner/spinner.component';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  selector: 'app-loading',
  imports: [SpinnerComponent, TranslatePipe],
  templateUrl: './loading.component.html',
  styleUrl: './loading.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoadingComponent {
  isLoading = input<boolean | null | undefined>(true);
  tip = input<string>('common.loading');
  protected loadingService = inject(LoadingService);
  private readonly cdr = inject(ChangeDetectorRef);
  protected readonly spinning = computed(
    () => Boolean(this.isLoading()) || this.loadingService.isLoading(),
  );

  constructor() {
    effect(() => {
      this.spinning();
      this.cdr.markForCheck();
    });
  }
}
