import {
  ChangeDetectionStrategy,
  Component,
  input,
  output,
} from '@angular/core';

@Component({
  selector: 'app-switch',
  standalone: true,
  templateUrl: './app-switch.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AppSwitchComponent {
  readonly checked = input(false);
  readonly ariaLabel = input<string | null>(null);
  readonly checkedChange = output<boolean>();

  toggle() {
    this.checkedChange.emit(!this.checked());
  }
}
