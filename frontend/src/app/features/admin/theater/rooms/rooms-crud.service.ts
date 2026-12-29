import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { NzModalRef, NzModalService } from 'ng-zorro-antd/modal';
import { RoomService } from '@domain/theater/data-access/room.service';
import { SeatLayoutService } from '@domain/theater/data-access/seat-layout.service';
import { Room } from '@domain/theater/models/room.model';
import { ToastService } from '@core/services/toast/toast.service';
import { errorMessage } from '@shared/utils/error.helper';
import { CountdownConfirmComponent } from '@shared/components/countdown-confirm/countdown-confirm.component';
import { RoomsEditorService } from './rooms-editor.service';
import { remapSelectionAfterSave } from './rooms-layout.helper';

@Injectable()
export class RoomsCrudService {
  private roomService = inject(RoomService);
  private layoutService = inject(SeatLayoutService);
  private modalService = inject(NzModalService);
  private translate = inject(TranslateService);
  private toast = inject(ToastService);
  private destroyRef = inject(DestroyRef);
  private editor = inject(RoomsEditorService);

  readonly rooms = signal<Room[]>([]);
  readonly selectedRoom = signal<Room | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  loadRooms(theaterId: number, selectId?: number, onLoadedRoom?: (room: Room) => void) {
    if (!theaterId) return;
    this.loading.set(true);
    this.roomService.getByTheater(theaterId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (rooms) => {
        this.rooms.set(rooms);
        this.loading.set(false);
        const target = selectId ? rooms.find((r) => r.id === selectId) : !this.selectedRoom() ? rooms[0] : undefined;
        if (target && onLoadedRoom) onLoadedRoom(target);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }

  loadLayout(room: Room) {
    this.selectedRoom.set(room);
    this.editor.reset([]);
    this.loading.set(true);
    this.layoutService.getByRoom(room.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (layout) => {
        this.editor.layout.set(layout);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }

  updateRoom(editing: Room, theaterId: number, name: string, roomType: string, onDone: () => void) {
    this.saving.set(true);
    this.roomService
      .update(editing.id, { name, roomType, totalSeats: editing.totalSeats })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.saving.set(false);
          onDone();
          this.loadRooms(theaterId);
        },
        error: (err) => {
          this.error.set(errorMessage(err));
          this.saving.set(false);
        },
      });
  }

  createRoomOptimistic(
    theaterId: number,
    name: string,
    roomType: string,
    sourceId: number | null,
    onEnterEdit: (editing: boolean) => void,
  ) {
    const tempId = -Date.now();
    const tempRoom: Room = { id: tempId, theaterId, name, roomType, totalSeats: 0, seatCount: 0 };
    this.rooms.update((list) => [...list, tempRoom]);
    this.selectedRoom.set(tempRoom);
    this.editor.reset([]);
    onEnterEdit(true);
    this.loading.set(false);
    this.saving.set(true);

    this.roomService
      .create(theaterId, { name, roomType, totalSeats: 0 })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (created) => {
          this.saving.set(false);
          if (!created) {
            this.rooms.update((list) => list.filter((r) => r.id !== tempId));
            this.loadRooms(theaterId);
            return;
          }
          this.rooms.update((list) => list.map((r) => (r.id === tempId ? created : r)));
          this.selectedRoom.set(created);
          if (sourceId) this.copyLayoutFrom(sourceId, created.id);
        },
        error: (err) => {
          this.rooms.update((list) => list.filter((r) => r.id !== tempId));
          if (this.selectedRoom()?.id === tempId) {
            this.selectedRoom.set(null);
            this.editor.reset([]);
            onEnterEdit(false);
          }
          this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.room.createFailedTitle'), message: errorMessage(err), position: 'top' });
          this.saving.set(false);
        },
      });
  }

  private copyLayoutFrom(sourceId: number, targetRoomId: number) {
    this.loading.set(true);
    this.layoutService.getByRoom(sourceId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (source) => {
        this.editor.layout.set(source.map((s, i) => ({ ...s, id: -Date.now() - i, roomId: targetRoomId })));
        this.editor.dirty.set(true);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }

  cloneRoom(room: Room, theaterId: number) {
    const newName = `${room.name} (Copy)`;
    this.saving.set(true);
    this.roomService.clone(room.id, newName).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (created) => {
        this.saving.set(false);
        if (created) {
          this.rooms.update((list) => [...list, created]);
          this.selectedRoom.set(created);
        } else {
          this.loadRooms(theaterId);
        }
        this.toast.createNotification({ type: 'success', title: 'Đã nhân bản phòng', message: newName, position: 'top' });
      },
      error: (err) => {
        this.saving.set(false);
        this.toast.createNotification({ type: 'error', title: 'Nhân bản thất bại', message: errorMessage(err), position: 'top' });
      },
    });
  }

  deleteRoomWithCountdown(room: Room, onClearEdit: () => void) {
    const modal: NzModalRef = this.modalService.create({
      nzTitle: this.translate.instant('admin.room.deleteTitle'),
      nzContent: CountdownConfirmComponent,
      nzData: {
        seconds: 20,
        message: this.translate.instant('admin.room.deleteRoomCountdown', { name: room.name }),
        autoCancelLabel: this.translate.instant('admin.room.autoCancel'),
      },
      nzFooter: [
        { label: this.translate.instant('common.cancel'), onClick: () => modal.destroy() },
        {
          label: this.translate.instant('common.delete'),
          type: 'primary',
          danger: true,
          onClick: () => {
            modal.destroy();
            this.deleteRoomOptimistic(room, onClearEdit);
          },
        },
      ],
      nzClosable: false,
      nzMaskClosable: false,
    });
  }

  private deleteRoomOptimistic(room: Room, onClearEdit: () => void) {
    const idx = this.rooms().findIndex((r) => r.id === room.id);
    const wasSelected = this.selectedRoom()?.id === room.id;
    const layoutBackup = this.editor.layout();
    this.rooms.update((l) => l.filter((r) => r.id !== room.id));
    if (wasSelected) {
      this.selectedRoom.set(null);
      this.editor.reset([]);
      onClearEdit();
    }
    this.roomService.remove(room.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      error: (err) => {
        this.rooms.update((l) => { const next = [...l]; next.splice(Math.min(idx, next.length), 0, room); return next; });
        if (wasSelected) {
          this.selectedRoom.set(room);
          this.editor.layout.set(layoutBackup);
        }
        this.toast.createNotification({ type: 'error', title: this.translate.instant('admin.room.deleteFailedTitle'), message: errorMessage(err), position: 'top' });
      },
    });
  }

  saveLayout(onSavedSelection: () => void) {
    const room = this.selectedRoom();
    if (!room || !this.editor.dirty()) return;
    this.editor.disarm();
    this.saving.set(true);
    const payload = this.editor.layout().map((s) => ({
      rowLabel: s.rowLabel,
      seatNumber: s.seatNumber,
      seatType: s.seatType,
      posX: s.posX,
      posY: s.posY,
    }));
    this.layoutService.replaceLayout(room.id, payload).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (layout) => {
        const kept = remapSelectionAfterSave(this.editor.layout(), this.editor.selectedIds(), layout);
        this.editor.layout.set(layout);
        this.editor.selectedIds.set(new Set(kept));
        if (kept.length > 0) {
          this.editor.lastSelectedId.set(kept[kept.length - 1]);
          onSavedSelection();
        }
        this.editor.deletedGhosts.set(new Set());
        this.editor.dirty.set(false);
        this.saving.set(false);
        this.rooms.update((list) => list.map((r) => (r.id === room.id ? { ...r, totalSeats: layout.length } : r)));
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.saving.set(false);
      },
    });
  }
}
