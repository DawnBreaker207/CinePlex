import {
  Component,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NzModalRef } from 'ng-zorro-antd/modal';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { Theater } from '@domain/theater/models/theater.model';
import { TranslatePipe } from '@ngx-translate/core';

@Component({
  selector: 'app-theater',
  imports: [FormsModule, NzSelectModule, TranslatePipe],
  templateUrl: './theater.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TheaterModalComponent implements OnInit {
  private modelRef = inject(NzModalRef);
  theaters = signal<Theater[]>([]);
  selectedTheaterId = signal<number | null>(null);

  ngOnInit() {
    const { theaters, selectedTheaterId } = this.modelRef.getConfig().nzData;
    this.theaters.set(theaters);
    this.selectedTheaterId.set(selectedTheaterId);
  }

  onSelect(theaterId: number) {
    this.selectedTheaterId.set(theaterId);
    this.modelRef.close(theaterId);
  }
}
