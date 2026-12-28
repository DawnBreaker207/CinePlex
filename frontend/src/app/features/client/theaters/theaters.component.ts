import {
  Component,
  computed,
  effect,
  inject,
  untracked,
  ChangeDetectionStrategy,
} from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { TranslatePipe } from '@ngx-translate/core';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { RoomService } from '@domain/theater/data-access/room.service';
import { Room } from '@domain/theater/models/room.model';
import { ShowtimesComponent } from '@features/client/showtimes/showtimes.component';

@Component({
  selector: 'app-theaters',
  imports: [
    NzEmptyModule,
    NzButtonModule,
    NzIconModule,
    NzTagModule,
    TranslatePipe,
    ShowtimesComponent,
  ],
  templateUrl: './theaters.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TheatersComponent {
  private theaterStore = inject(TheaterStore);
  private roomService = inject(RoomService);

  readonly theaterId = this.theaterStore.selectedTheaterId;
  readonly theater = computed(() => {
    const id = this.theaterId();
    const sel = this.theaterStore.selectedTheater();
    if (sel && (id == null || sel.id === id)) return sel;
    return id != null ? this.theaterStore.getTheaterById(id) : sel;
  });

  // Keyed by theaterId — cancels the previous theater's in-flight request.
  private readonly roomsResource = rxResource({
    params: () => this.theaterId() ?? undefined,
    stream: ({ params: id }) => this.roomService.getByTheater(id),
    defaultValue: [] as Room[],
  });

  readonly rooms = this.roomsResource.value;
  readonly roomsError = this.roomsResource.error;

  constructor() {
    effect(() => {
      const id = this.theaterId();
      const loadedId = this.theaterStore.selectedTheater()?.id;
      if (id != null && loadedId !== id) {
        untracked(() => this.theaterStore.loadTheater(id));
      }
    });
  }

  reloadRooms(): void {
    this.roomsResource.reload();
  }
}
