import {
  Component,
  computed,
  inject,
  OnInit,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzDropDownModule } from 'ng-zorro-antd/dropdown';
import { NzMenuModule } from 'ng-zorro-antd/menu';
import { TranslateService } from '@ngx-translate/core';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { StorageService } from '@core/services/browser/storage.service';
import { Theater } from '@domain/theater/models/theater.model';

@Component({
  selector: 'app-theater-select',
  imports: [FormsModule, NzIconDirective, NzDropDownModule, NzMenuModule],
  templateUrl: './select.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SelectShowtimeComponent implements OnInit {
  private theaterStore = inject(TheaterStore);
  private showtimeStore = inject(ShowtimeStore);
  private storage = inject(StorageService);
  private translate = inject(TranslateService);

  private theaters = this.theaterStore.theaters;
  private selectedTheaterId = this.theaterStore.selectedTheaterId;

  readonly theaterList = this.theaters;
  readonly currentTheaterId = this.selectedTheaterId;
  readonly loading = this.theaterStore.loading;

  readonly selectTheaterName = computed(() => {
    const found = this.theaters().find(
      (t: Theater) => t.id === this.selectedTheaterId(),
    );
    return found ? found.name : this.translate.instant('home.selectTheater');
  });

  ngOnInit(): void {
    if (this.theaterStore.theaters().length === 0 && !this.theaterStore.loading()) {
      this.theaterStore.loadTheaters({ page: 0, size: 50 });
    }
  }

  onOpenChange(visible: boolean): void {
    if (visible && this.theaterStore.theaters().length === 0 && !this.theaterStore.loading()) {
      this.theaterStore.loadTheaters({ page: 0, size: 50 });
    }
  }

  reloadTheaters(): void {
    this.theaterStore.loadTheaters({ page: 0, size: 50 });
  }

  onSelect(theaterId: number): void {
    this.theaterStore.setSelectedTheaterId(theaterId);
    this.storage.setSelectedTheaterId(theaterId);
    this.showtimeStore.loadShowtimesByTheaterId({
      theaterId,
      page: 0,
      size: 100,
    });
  }
}