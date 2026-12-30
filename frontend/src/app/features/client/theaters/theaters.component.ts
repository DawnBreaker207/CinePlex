import {
  Component,
  computed,
  effect,
  inject,
  OnInit,
  untracked,
  ChangeDetectionStrategy,
} from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { Router } from '@angular/router';
import { NzEmptyModule } from 'ng-zorro-antd/empty';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { RoomService } from '@domain/theater/data-access/room.service';
import { Room } from '@domain/theater/models/room.model';
import { Theater } from '@domain/theater/models/theater.model';
import { catchError, of } from 'rxjs';

const THEATER_IMAGES = [
  'assets/theaters/cineplex-auditorium.jpg',
];

@Component({
  selector: 'app-theaters',
  imports: [
    NzEmptyModule,
    NzButtonModule,
    NzIconModule,
    TranslatePipe,
  ],
  templateUrl: './theaters.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TheatersComponent implements OnInit {
  private readonly theaterStore = inject(TheaterStore);
  private readonly roomService = inject(RoomService);
  private readonly router = inject(Router);
  private readonly sanitizer = inject(DomSanitizer);

  readonly theaters = this.theaterStore.theaters;
  readonly loading = this.theaterStore.loading;
  readonly selectedTheaterId = this.theaterStore.selectedTheaterId;

  readonly amenities = [
    { icon: 'car', label: 'Gửi xe máy & ô tô', desc: 'Hầm giữ xe rộng rãi, an ninh 24/7' },
    { icon: 'wifi', label: 'Wi-Fi miễn phí', desc: 'Phủ sóng toàn bộ sảnh chờ và quầy vé' },
    { icon: 'shopping', label: 'Quầy bắp nước', desc: 'Đặt kèm combo ngay lúc mua vé online' },
    { icon: 'qrcode', label: 'Thanh toán QR', desc: 'Hỗ trợ VietQR, VNPay và ví điện tử' },
  ];

  // Single source of truth: always follows the theater selected in the Header
  readonly activeTheater = computed<Theater | null>(() => {
    const id = this.selectedTheaterId();
    const sel = this.theaterStore.selectedTheater();
    if (sel && (id == null || sel.id === id)) return sel;
    if (id != null) return this.theaterStore.getTheaterById(id) ?? this.theaters()[0] ?? null;
    return this.theaters()[0] ?? null;
  });

  readonly activeIndex = computed(() => {
    const current = this.activeTheater();
    if (!current) return 0;
    const idx = this.theaters().findIndex((t) => t.id === current.id);
    return idx >= 0 ? idx : 0;
  });

  readonly activeImage = computed(
    () => THEATER_IMAGES[this.activeIndex() % THEATER_IMAGES.length],
  );

  // Automatically refetches rooms whenever Header theater changes
  private readonly roomsResource = rxResource({
    params: () => this.activeTheater()?.id ?? undefined,
    stream: ({ params: id }) => this.roomService.getByTheater(id).pipe(catchError(() => of([] as Room[]))),
    defaultValue: [] as Room[],
  });

  readonly activeRooms = this.roomsResource.value;

  readonly activeMapsUrl = computed(() => {
    const t = this.activeTheater();
    if (!t) return 'https://www.google.com/maps';
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${t.name} ${t.location}`)}`;
  });

  readonly activeMapEmbedUrl = computed<SafeResourceUrl | null>(() => {
    const t = this.activeTheater();
    if (!t) return null;
    const q = encodeURIComponent(`${t.name}, ${t.location}`);
    return this.sanitizer.bypassSecurityTrustResourceUrl(
      `https://maps.google.com/maps?q=${q}&t=&z=15&ie=UTF8&iwloc=&output=embed`,
    );
  });

  constructor() {
    effect(() => {
      const id = this.selectedTheaterId();
      const loadedId = this.theaterStore.selectedTheater()?.id;
      if (id != null && loadedId !== id) {
        untracked(() => this.theaterStore.loadTheater(id));
      }
    });
  }

  ngOnInit(): void {
    if (this.theaters().length === 0) {
      this.theaterStore.loadTheaters({ page: 0, size: 50 });
    }
  }

  viewShowtimes(theater: Theater): void {
    void this.router.navigate(['/showtimes'], { queryParams: { theater: theater.id } });
  }
}
