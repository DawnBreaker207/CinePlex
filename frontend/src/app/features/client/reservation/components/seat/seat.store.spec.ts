import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { SeatStore } from './seat.store';
import { SeatService } from '@domain/seat/data-access/seat.service';
import { ReservationService } from '@domain/reservation/data-access/reservation.service';
import { SseService } from '@core/services/realtime/sse.service';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { ToastService } from '@core/services/ui/toast.service';
import { TranslateService } from '@ngx-translate/core';
import { Seat } from '@domain/seat/models/seat.model';

describe('SeatStore', () => {
  const sampleSeats: Seat[] = [
    { id: 1, seatNumber: 'A1', status: 'AVAILABLE', seatType: 'NORMAL', price: 70000 } as Seat,
    { id: 2, seatNumber: 'A2', status: 'AVAILABLE', seatType: 'VIP', price: 110000 } as Seat,
    { id: 3, seatNumber: 'A3', status: 'BOOKED', seatType: 'NORMAL', price: 70000 } as Seat,
  ];

  let store: InstanceType<typeof SeatStore>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        { provide: SeatService, useValue: { getSeatByShowtime: () => of(sampleSeats) } },
        { provide: ReservationService, useValue: {} },
        { provide: SseService, useValue: { connect: () => of() } },
        { provide: ShowtimeStore, useValue: { selectedShowtime: () => ({ price: 70000, vipPrice: 110000 }) } },
        { provide: ToastService, useValue: { createNotification: jasmine.createSpy('notify') } },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    store = TestBed.inject(SeatStore);
    store.loadSeats({ showtimeId: 10 });
  });

  it('toggles available seats and ignores booked seats', () => {
    store.toggleSeat(sampleSeats[0]);
    store.toggleSeat(sampleSeats[1]);
    store.toggleSeat(sampleSeats[2]); // BOOKED -> ignored
    expect(store.selectSeatsCount()).toBe(2);
    expect(store.totalPrice()).toBe(180000);

    store.toggleSeat(sampleSeats[0]);
    expect(store.selectSeatsCount()).toBe(1);
    expect(store.totalPrice()).toBe(110000);
  });
});
