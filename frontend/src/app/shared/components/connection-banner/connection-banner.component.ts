import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { NetworkService } from '@core/services/network/network.service';
import { NzAlertModule } from 'ng-zorro-antd/alert';

@Component({
  selector: 'app-connection-banner',
  imports: [NzAlertModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (!network.isOnline()) {
      <div class="sticky top-0 z-50 px-4 py-2 bg-amber-500/15 border-b border-amber-500/40">
        <nz-alert
          nzType="warning"
          nzBanner
          nzShowIcon
          nzMessage="Mất kết nối mạng. Một số thao tác đặt vé tạm thời không khả dụng."
        />
      </div>
    }
  `,
})
export class ConnectionBannerComponent {
  readonly network = inject(NetworkService);
}
