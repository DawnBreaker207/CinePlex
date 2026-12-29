import {
  SeatTemplate,
  SeatTemplateType,
  SEAT_TYPES,
} from '@domain/theater/models/seat-template.model';
import { buildFixedRow } from '@shared/utils/seat-layout';

export interface PillPosition {
  top: number;
  left: number;
  below: boolean;
}

export function groupSeatsByRow(layout: SeatTemplate[]) {
  const groups = new Map<string, SeatTemplate[]>();
  for (const s of layout) {
    const list = groups.get(s.rowLabel) ?? [];
    list.push(s);
    groups.set(s.rowLabel, list);
  }
  return [...groups.entries()]
    .sort(([a], [b]) => (a.length === b.length ? a.localeCompare(b) : a.length - b.length))
    .map(([row, seats]) => ({
      row,
      seats,
      cells: buildFixedRow(seats),
    }));
}

export function countSeatTypes(layout: SeatTemplate[]) {
  const counts = new Map<SeatTemplateType, number>(SEAT_TYPES.map((t) => [t, 0]));
  for (const s of layout) {
    const t = s.seatType as SeatTemplateType;
    if (counts.has(t)) counts.set(t, (counts.get(t) ?? 0) + 1);
  }
  return SEAT_TYPES.map((type) => ({ type, count: counts.get(type) ?? 0 }));
}

export function computePillPosition(
  panel: HTMLElement | undefined,
  seatId: number | null,
): PillPosition | null {
  if (!panel || !seatId) return null;
  const seatEl = panel.querySelector(`[data-seat-id="${seatId}"]`);
  if (!seatEl) return null;

  const pr = panel.getBoundingClientRect();
  const sr = seatEl.getBoundingClientRect();
  const top = Math.max(sr.top - pr.top + panel.scrollTop + sr.height / 2 - 20, 0);
  const rightSide = sr.right - pr.left + panel.scrollLeft + 12;
  if (rightSide + 230 > pr.width) {
    return {
      top,
      left: Math.max(sr.left - pr.left + panel.scrollLeft - 230 - 12, 0),
      below: false,
    };
  }
  return { top, left: rightSide, below: false };
}
