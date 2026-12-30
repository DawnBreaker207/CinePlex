import { SeatTemplate, SeatTemplateType } from '@domain/theater/models/seat-template.model';

/**
 * Pure, immutable layout manipulation helpers extracted from RoomsComponent (SRP/DRY).
 */
export function findCouplePartner(
  layout: readonly SeatTemplate[],
  seat: SeatTemplate,
): SeatTemplate | undefined {
  return layout.find(
    (s) =>
      s.rowLabel === seat.rowLabel &&
      s.seatType === 'COUPLE' &&
      Math.abs(s.seatNumber - seat.seatNumber) === 1,
  );
}

export function applySeatTypeToIds(
  layout: readonly SeatTemplate[],
  ids: ReadonlySet<number>,
  seatType: SeatTemplateType,
): SeatTemplate[] {
  return layout.map((s) => (ids.has(s.id) ? { ...s, seatType } : s));
}

export function removeSeatsByIds(
  layout: readonly SeatTemplate[],
  ids: ReadonlySet<number>,
): SeatTemplate[] {
  return layout.filter((s) => !ids.has(s.id));
}

export function removeRowFromLayout(
  layout: readonly SeatTemplate[],
  rowLabel: string,
): SeatTemplate[] {
  return layout.filter((s) => s.rowLabel !== rowLabel);
}

export function createSeatAtPosition(
  roomId: number,
  rowLabel: string,
  seatNumber: number,
  posY: number,
): SeatTemplate {
  return {
    id: -Date.now(),
    roomId,
    rowLabel,
    seatNumber,
    seatType: 'NORMAL',
    posX: seatNumber,
    posY,
  };
}

export function seatGhostKey(seat: Pick<SeatTemplate, 'rowLabel' | 'seatNumber'>): string {
  return `${seat.rowLabel}-${seat.seatNumber}`;
}
