import { TranslateService } from '@ngx-translate/core';
import { Reservation } from '@domain/reservation/models/reservation.model';

export interface CheckinWindowBadge {
  status: 'VALID' | 'EARLY' | 'LATE';
  text: string;
  badgeClass: string;
}

export function buildCheckInTicketMeta(res: Reservation, translate: TranslateService) {
  const t = translate.instant.bind(translate);
  const rawTime = String(res.showtime.showTime ?? '');
  const timeText = /^\d{2}:\d{2}/.test(rawTime)
    ? rawTime.slice(0, 5)
    : new Date(res.showtime.showTime).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  const theaterValue = res.showtime.theaterLocation
    ? `${res.showtime.theaterName} • ${res.showtime.theaterLocation}`
    : res.showtime.theaterName;
  return [
    { label: t('checkin.theater'), value: theaterValue },
    {
      label: t('checkin.showtime'),
      value: `${new Date(res.showtime.showDate).toLocaleDateString('vi-VN')} ${timeText}`,
      accent: true,
    },
    { label: t('checkin.customer'), value: res.user.username },
    { label: t('checkin.seats'), value: res.seats.join(', ') },
  ];
}

export function computeCheckinWindow(res: Reservation, translate: TranslateService): CheckinWindowBadge {
  try {
    const showDate = new Date(res.showtime.showDate);
    const rawTime = String(res.showtime.showTime ?? '');
    let hours = 0;
    let minutes = 0;
    if (/^\d{2}:\d{2}/.test(rawTime)) {
      const [h, m] = rawTime.split(':').map(Number);
      hours = h || 0;
      minutes = m || 0;
    } else {
      const showTime = new Date(res.showtime.showTime);
      hours = showTime.getHours();
      minutes = showTime.getMinutes();
    }
    const showDateTime = new Date(showDate.getFullYear(), showDate.getMonth(), showDate.getDate(), hours, minutes);
    const now = new Date();
    const openWindow = new Date(showDateTime.getTime() - 30 * 60 * 1000);
    const closeWindow = new Date(showDateTime.getTime() + 20 * 60 * 1000);

    if (now < openWindow) {
      return {
        status: 'EARLY',
        text: translate.instant('checkin.windowEarly'),
        badgeClass: 'text-amber-500 bg-amber-500/10 border-amber-500/30',
      };
    }
    if (now > closeWindow) {
      return {
        status: 'LATE',
        text: translate.instant('checkin.windowLate'),
        badgeClass: 'text-red-500 bg-red-500/10 border-red-500/30',
      };
    }
    return {
      status: 'VALID',
      text: translate.instant('checkin.windowValid'),
      badgeClass: 'text-emerald-500 bg-emerald-500/10 border-emerald-500/30',
    };
  } catch {
    return {
      status: 'VALID',
      text: translate.instant('checkin.windowValidShort'),
      badgeClass: 'text-emerald-500 bg-emerald-500/10 border-emerald-500/30',
    };
  }
}
