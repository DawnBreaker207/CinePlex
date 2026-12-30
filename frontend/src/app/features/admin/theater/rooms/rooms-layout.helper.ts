import { SeatTemplate } from '@domain/theater/models/seat-template.model';
import { FIXED_COLUMNS } from '@shared/utils/seat-layout';

export function sortSelectedTemplates(
  layout: SeatTemplate[],
  selectedIds: Set<number>,
): SeatTemplate[] {
  const byId = new Map(layout.map((s) => [s.id, s]));
  return [...selectedIds]
    .map((id) => byId.get(id))
    .filter((s): s is SeatTemplate => !!s)
    .sort((a, b) =>
      a.rowLabel === b.rowLabel
        ? a.seatNumber - b.seatNumber
        : a.rowLabel.localeCompare(b.rowLabel),
    );
}

export function createRowSeats(
  existingRows: string[],
  roomId: number,
): SeatTemplate[] {
  const nextChar = existingRows.length
    ? String.fromCharCode(existingRows[existingRows.length - 1].charCodeAt(0) + 1)
    : 'A';
  const baseId = -Date.now();
  return Array.from({ length: FIXED_COLUMNS }, (_, i) => ({
    id: baseId - i,
    roomId,
    rowLabel: nextChar,
    seatNumber: i + 1,
    seatType: 'NORMAL',
    posX: i + 1,
    posY: existingRows.length,
  }));
}

export function cloneRowInLayout(
  layout: SeatTemplate[],
  labels: string[],
  rowLabel: string,
): SeatTemplate[] {
  const idx = labels.indexOf(rowLabel);
  if (idx < 0) return layout;
  const shift = (label: string) => String.fromCharCode(label.charCodeAt(0) + 1);
  const newLabel = shift(rowLabel);
  const baseId = -Date.now();

  const renamed = layout.map((s) => {
    const i = labels.indexOf(s.rowLabel);
    return i > idx ? { ...s, rowLabel: shift(s.rowLabel), posY: i + 1 } : s;
  });

  const clones = renamed
    .filter((s) => s.rowLabel === rowLabel)
    .map((s, i) => ({
      ...s,
      id: baseId - i,
      rowLabel: newLabel,
      posY: idx + 1,
    }));

  return [...renamed, ...clones];
}

export function remapSelectionAfterSave(
  previousLayout: SeatTemplate[],
  previousSelectedIds: Set<number>,
  savedLayout: SeatTemplate[],
): number[] {
  const keys = new Set(
    [...previousSelectedIds]
      .map((id) => previousLayout.find((s) => s.id === id))
      .filter((s): s is SeatTemplate => !!s)
      .map((s) => `${s.rowLabel}-${s.seatNumber}`),
  );
  return savedLayout
    .filter((s) => keys.has(`${s.rowLabel}-${s.seatNumber}`))
    .map((s) => s.id);
}
