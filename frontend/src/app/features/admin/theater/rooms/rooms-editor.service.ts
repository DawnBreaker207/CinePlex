import { computed, Injectable, signal } from '@angular/core';
import {
  SeatTemplate,
  SeatTemplateType,
} from '@domain/theater/models/seat-template.model';
import { canMerge } from '@shared/utils/seat-layout';
import {
  cloneRowInLayout,
  createRowSeats,
  sortSelectedTemplates,
} from './rooms-layout.helper';
import {
  applySeatTypeToIds,
  createSeatAtPosition,
  findCouplePartner,
  removeRowFromLayout,
  removeSeatsByIds,
  seatGhostKey,
} from './rooms-layout-ops.helper';
import { countSeatTypes, groupSeatsByRow } from './rooms-pill.helper';

@Injectable()
export class RoomsEditorService {
  readonly maxRows = 26;

  readonly layout = signal<SeatTemplate[]>([]);
  readonly selectedIds = signal<Set<number>>(new Set());
  readonly deletedGhosts = signal<Set<string>>(new Set());
  readonly dirty = signal(false);
  readonly lastSelectedId = signal<number | null>(null);
  readonly pendingMerge = signal<SeatTemplate | null>(null);
  lastTap: { id: number; time: number } | null = null;

  readonly totalSeats = computed(() => this.layout().length);
  readonly selectedCount = computed(() => this.selectedIds().size);
  readonly grouped = computed(() => groupSeatsByRow(this.layout()));
  readonly typeCounts = computed(() => countSeatTypes(this.layout()));
  readonly rowsFull = computed(() => this.grouped().length >= this.maxRows);

  reset(nextLayout: SeatTemplate[] = []) {
    this.layout.set(nextLayout);
    this.clearSelection();
    this.deletedGhosts.set(new Set());
    this.dirty.set(false);
    this.disarm();
    this.lastTap = null;
  }

  disarm() {
    this.pendingMerge.set(null);
  }

  clearSelection() {
    this.selectedIds.set(new Set());
    this.lastSelectedId.set(null);
  }

  addSelection(ids: number[]) {
    if (ids.length === 0) return;
    this.selectedIds.update((set) => {
      const next = new Set(set);
      ids.forEach((id) => next.add(id));
      return next;
    });
    this.lastSelectedId.set(ids[ids.length - 1]);
  }

  toggleSelect(seat: SeatTemplate) {
    this.selectedIds.update((set) => {
      const next = new Set(set);
      if (next.has(seat.id)) next.delete(seat.id);
      else next.add(seat.id);
      return next;
    });
    this.lastSelectedId.set(seat.id);
  }

  togglePair(seat: SeatTemplate) {
    const partner = this.findPartner(seat);
    const ids = partner ? [seat.id, partner.id] : [seat.id];
    this.selectedIds.update((set) => {
      const next = new Set(set);
      const allIn = ids.every((id) => next.has(id));
      ids.forEach((id) => (allIn ? next.delete(id) : next.add(id)));
      return next;
    });
    this.lastSelectedId.set(seat.id);
  }

  selectRow(rowLabel: string) {
    this.addSelection(
      this.layout()
        .filter((s) => s.rowLabel === rowLabel)
        .map((s) => s.id),
    );
  }

  findPartner(seat: SeatTemplate): SeatTemplate | undefined {
    return findCouplePartner(this.layout(), seat);
  }

  selectedTemplates(): SeatTemplate[] {
    return sortSelectedTemplates(this.layout(), this.selectedIds());
  }

  selectionHasCouple(): boolean {
    return this.selectedTemplates().some((s) => s.seatType === 'COUPLE');
  }

  canMakeCouple(): boolean {
    const seats = this.selectedTemplates();
    return seats.length === 2 && canMerge(seats);
  }

  mergePair(a: SeatTemplate, b: SeatTemplate): boolean {
    const wasSelected = this.selectedIds().has(a.id) || this.selectedIds().has(b.id);
    const ids = new Set([a.id, b.id]);
    this.layout.update((list) => applySeatTypeToIds(list, ids, 'COUPLE'));
    if (wasSelected) {
      this.selectedIds.set(new Set(ids));
      this.lastSelectedId.set(b.id);
    } else {
      this.selectedIds.set(new Set());
    }
    this.dirty.set(true);
    return wasSelected;
  }

  splitPair(seat: SeatTemplate): boolean {
    const partner = this.findPartner(seat);
    if (!partner) return false;
    const ids = new Set([seat.id, partner.id]);
    const wasSelected = this.selectedIds().has(seat.id) || this.selectedIds().has(partner.id);
    this.layout.update((list) => applySeatTypeToIds(list, ids, 'NORMAL'));
    this.selectedIds.set(wasSelected ? new Set(ids) : new Set());
    if (wasSelected) this.lastSelectedId.set(partner.id);
    this.dirty.set(true);
    return wasSelected;
  }

  applyTypeToSelected(type: SeatTemplateType): { merged: boolean; changed: boolean } {
    if (type === 'COUPLE') {
      const seats = this.selectedTemplates();
      if (seats.length !== 2 || !canMerge(seats)) return { merged: false, changed: false };
      this.disarm();
      return { merged: this.mergePair(seats[0], seats[1]), changed: true };
    }
    const ids = this.selectedIds();
    if (ids.size === 0) return { merged: false, changed: false };
    this.disarm();
    this.layout.update((list) => applySeatTypeToIds(list, ids, type));
    this.dirty.set(true);
    return { merged: false, changed: true };
  }

  addSeatAt(roomId: number, rowLabel: string, seatNumber: number): boolean {
    if (this.layout().some((s) => s.rowLabel === rowLabel && s.seatNumber === seatNumber)) {
      return false;
    }
    this.disarm();
    this.deletedGhosts.update((set) => {
      const next = new Set(set);
      next.delete(`${rowLabel}-${seatNumber}`);
      return next;
    });
    const posY = this.grouped().findIndex((g) => g.row === rowLabel);
    this.layout.update((list) => [...list, createSeatAtPosition(roomId, rowLabel, seatNumber, posY)]);
    this.dirty.set(true);
    return true;
  }

  removeSeats(seats: SeatTemplate[]) {
    this.disarm();
    const ids = new Set(seats.map((s) => s.id));
    this.deletedGhosts.update((set) => {
      const next = new Set(set);
      seats.forEach((s) => next.add(seatGhostKey(s)));
      return next;
    });
    this.layout.update((list) => removeSeatsByIds(list, ids));
    this.selectedIds.update((set) => {
      const next = new Set(set);
      ids.forEach((id) => next.delete(id));
      return next;
    });
    this.dirty.set(true);
  }

  deleteRow(rowLabel: string) {
    this.disarm();
    this.layout.update((list) => removeRowFromLayout(list, rowLabel));
    this.selectedIds.set(new Set());
    this.dirty.set(true);
  }

  addRow(roomId: number): boolean {
    if (this.rowsFull()) return false;
    this.disarm();
    const rows = this.grouped().map((g) => g.row);
    this.layout.update((list) => [...list, ...createRowSeats(rows, roomId)]);
    this.dirty.set(true);
    return true;
  }

  cloneRow(rowLabel: string): boolean {
    if (this.rowsFull()) return false;
    const labels = this.grouped().map((g) => g.row);
    if (!labels.includes(rowLabel)) return false;
    this.disarm();
    this.layout.update((list) => cloneRowInLayout(list, labels, rowLabel));
    this.selectedIds.set(new Set());
    this.dirty.set(true);
    return true;
  }
}
