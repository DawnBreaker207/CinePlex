import dayjs from 'dayjs';

export const formatDate = (date?: Date | string): string => {
  if (!date) return '';
  return dayjs(date).format('YYYY-MM-DD').toString();
};
export const formatDisplayDate = (date?: Date | string): string => {
  if (!date) return '';
  return dayjs(date).format('DD/MM/YYYY').toString();
};
export const formatTime = (date?: Date | string): string | undefined => {
  if (!date) return undefined;
  return dayjs(date).format('HH:mm:ss').toString();
};
export const timeFormat = (time: Date | string | null | undefined) => {
  if (!time) return '-';
  const today = dayjs().format('YYYY-MM-DD');
  const dateTime = dayjs(`${today} ${time}`, 'YYYY-MM-DD HH:mm:ss');
  if (!dateTime.isValid()) return '-';
  return dateTime.format('HH:mm');
};

export const timeFormatDay = (time: Date | string | null | undefined) => {
  if (!time) return '-';
  const today = dayjs().format('YYYY-MM-DD');
  const dateTime = dayjs(`${today} ${time}`, 'YYYY-MM-DD HH:mm:ss');
  if (!dateTime.isValid()) return '-';
  return dateTime;
};

/**
 * Formats either "HH:mm[:ss]" strings or ISO Date/string timestamps into "HH:mm".
 * Shared across check-in and counter-sale screens.
 */
export const formatClockTime = (raw: string | Date | undefined | null): string => {
  if (!raw) return '--:--';
  const str = String(raw);
  if (/^\d{2}:\d{2}/.test(str)) return str.slice(0, 5);
  const d = new Date(str);
  return Number.isNaN(d.getTime())
    ? '--:--'
    : d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
};
