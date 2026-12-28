import {
  Component,
  computed,
  inject,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NzIconDirective } from 'ng-zorro-antd/icon';
import { NzDropDownModule } from 'ng-zorro-antd/dropdown';
import { TranslateService } from '@ngx-translate/core';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { StorageService } from '@core/services/storage/storage.service';
import { Theater } from '@domain/theater/models/theater.model';

@Component({
  selector: 'app-theater-select',
  imports: [FormsModule, NzIconDirective, NzDropDownModule],
  templateUrl: './select.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SelectShowtimeComponent {
  private theaterStore = inject(TheaterStore);
  private showtimeStore = inject(ShowtimeStore);
  private storage = inject(StorageService);
  private translate = inject(TranslateService);

  private theaters = this.theaterStore.theaters;
  private selectedTheaterId = this.theaterStore.selectedTheaterId;

  readonly theaterList = this.theaters;
  readonly currentTheaterId = this.selectedTheaterId;
  readonly selectTheaterName = computed(() => {
    const found = this.theaters().find(
      (t: Theater) => t.id === this.selectedTheaterId(),
    );
    return found ? found.name : this.translate.instant('home.selectTheater');
  });

  onSelect(theaterId: number) {
    this.theaterStore.setSelectedTheaterId(theaterId);
    this.storage.setSelectedTheaterId(theaterId);
    this.showtimeStore.loadShowtimesByTheaterId({
      theaterId,
      page: 0,
      size: 100,
    });
  }
}
