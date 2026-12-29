import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  input,
  numberAttribute,
  OnInit,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { LucideAngularModule } from 'lucide-angular';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { NzDrawerModule, NzDrawerService } from 'ng-zorro-antd/drawer';
import { NzModalService } from 'ng-zorro-antd/modal';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TypeSheetComponent } from './type-sheet/type-sheet.component';
import { SeatGridComponent } from './seat-grid/seat-grid.component';
import { SelectionPillComponent } from './selection-pill/selection-pill.component';
import { TourGuideComponent } from './tour-guide/tour-guide.component';
import { Room } from '@domain/theater/models/room.model';
import { SeatTemplate, SeatTemplateType } from '@domain/theater/models/seat-template.model';
import { canMerge, seatTypeClass } from '@shared/utils/seat-layout';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { ErrorStateComponent } from '@shared/components/error-state/error-state.component';
import { confirmDelete } from '@shared/utils/confirm-delete';
import { ToastService } from '@core/services/ui/toast.service';
import { RoomsTourService } from './rooms-tour.service';
import { SeatHoldGestureService } from './seat-hold-gesture.service';
import { RoomsEditorService } from './rooms-editor.service';
import { RoomsCrudService } from './rooms-crud.service';
import { computePillPosition, PillPosition } from './rooms-pill.helper';

@Component({
  selector: 'app-rooms',
  imports: [
    FormsModule,
    NzButtonModule,
    NzInputModule,
    NzSelectModule,
    LucideAngularModule,
    NzTagModule,
    NzToolTipModule,
    NzDrawerModule,
    TranslatePipe,
    LoadingComponent,
    ErrorStateComponent,
    SeatGridComponent,
    SelectionPillComponent,
    TourGuideComponent,
  ],
  templateUrl: './rooms.component.html',
  styleUrl: './rooms.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService, RoomsTourService, SeatHoldGestureService, RoomsEditorService, RoomsCrudService],
  host: {
    '(window:beforeunload)': 'onBeforeUnload($event)',
    '(document:keydown.escape)': 'onEscape()',
  },
})
export class RoomsComponent implements OnInit {
  private modalService = inject(NzModalService);
  private drawerService = inject(NzDrawerService);
  private translate = inject(TranslateService);
  private toast = inject(ToastService);
  private destroyRef = inject(DestroyRef);
  readonly tour = inject(RoomsTourService);
  readonly gesture = inject(SeatHoldGestureService);
  readonly editor = inject(RoomsEditorService);
  readonly crud = inject(RoomsCrudService);

  // Template-facing aliases.
  readonly rooms = this.crud.rooms;
  readonly selectedRoom = this.crud.selectedRoom;
  readonly loading = this.crud.loading;
  readonly saving = this.crud.saving;
  readonly error = this.crud.error;
  readonly layout = this.editor.layout;
  readonly selectedIds = this.editor.selectedIds;
  readonly deletedGhosts = this.editor.deletedGhosts;
  readonly dirty = this.editor.dirty;
  readonly totalSeats = this.editor.totalSeats;
  readonly selectedCount = this.editor.selectedCount;
  readonly grouped = this.editor.grouped;
  readonly typeCounts = this.editor.typeCounts;
  readonly lastSelectedId = this.editor.lastSelectedId;
  readonly pendingMerge = this.editor.pendingMerge;
  readonly maxRows = this.editor.maxRows;

  theaterId = input(0, { transform: numberAttribute });
  readonly showRoomForm = signal(false);
  readonly editingRoom = signal<Room | null>(null);
  readonly editing = signal(false);
  readonly isCoarsePointer = signal(
    typeof window !== 'undefined' &&
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(pointer: coarse)').matches,
  );
  readonly pillPos = signal<PillPosition | null>(null);
  readonly pillHiddenByScroll = signal(false);
  readonly typeListOpen = signal(false);
  private scrollTimer: ReturnType<typeof setTimeout> | null = null;

  readonly layoutPanel = viewChild<ElementRef<HTMLElement>>('layoutPanel');
  readonly seatScroll = viewChild<ElementRef<HTMLElement>>('seatScroll');
  readonly roomName = signal('');
  readonly roomType = signal('2D');
  readonly copySourceId = signal<number | null>(null);

  ngOnInit() { this.loadRooms(); }
  onBeforeUnload(event: BeforeUnloadEvent) { if (this.dirty()) event.preventDefault(); }
  onEscape() { this.editor.disarm(); this.clearSelection(); }
  onPanelClick(event: MouseEvent) {
    const el = event.target as HTMLElement | null;
    if (el?.closest('button, nz-select, input, a, [role="button"]')) return;
    this.clearSelection();
  }
  deleteManyTitle(): string { return this.translate.instant('admin.room.deleteManyTitle', { n: this.selectedCount() }); }
  loadRooms(selectId?: number) { this.crud.loadRooms(this.theaterId(), selectId, (r) => this.doSelectRoom(r)); }
  openAdd() { this.editingRoom.set(null); this.roomName.set(''); this.roomType.set('2D'); this.copySourceId.set(null); this.showRoomForm.set(true); }
  openEdit(room: Room) { this.editingRoom.set(room); this.roomName.set(room.name); this.roomType.set(room.roomType); this.copySourceId.set(null); this.showRoomForm.set(true); }

  saveRoom() {
    const theaterId = this.theaterId();
    const name = this.roomName().trim();
    if (!theaterId || !name) return;
    const editing = this.editingRoom();
    if (editing) {
      this.crud.updateRoom(editing, theaterId, name, this.roomType(), () => this.showRoomForm.set(false));
      return;
    }
    this.showRoomForm.set(false);
    this.crud.createRoomOptimistic(theaterId, name, this.roomType(), this.copySourceId(), (v) => this.editing.set(v));
  }

  cloneRoom(room: Room) { this.crud.cloneRoom(room, this.theaterId()); }
  deleteRoom(room: Room) { this.crud.deleteRoomWithCountdown(room, () => this.editing.set(false)); }

  private confirmDiscard(onLeave: () => void) {
    this.modalService.confirm({
      nzTitle: this.translate.instant('admin.room.discardTitle'),
      nzContent: this.translate.instant('admin.room.discardContent'),
      nzOkText: this.translate.instant('admin.room.stayEditing'),
      nzCancelText: this.translate.instant('admin.room.discardOk'),
      nzClosable: false,
      nzMaskClosable: false,
      nzOnOk: () => {},
      nzOnCancel: () => onLeave(),
    });
  }

  selectRoom(room: Room) {
    if (this.dirty()) { this.confirmDiscard(() => this.doSelectRoom(room)); return; }
    this.doSelectRoom(room);
  }

  toggleEditing() {
    if (this.editing() && this.dirty()) {
      this.confirmDiscard(() => { this.editing.set(false); this.doSelectRoom(this.selectedRoom()!); });
      return;
    }
    this.editing.update((v) => !v);
    if (!this.editing()) { this.editor.disarm(); this.editor.lastTap = null; this.clearSelection(); return; }
    this.tour.maybeStart();
    try {
      if (!localStorage.getItem('rooms-hold-hint-shown')) {
        localStorage.setItem('rooms-hold-hint-shown', '1');
        this.toast.createNotification({ type: 'info', title: this.translate.instant('admin.room.noticeTitle'), message: this.translate.instant('admin.room.holdHint'), position: 'top' });
      }
    } catch { /* storage unavailable */ }
  }

  private doSelectRoom(room: Room) {
    this.clearSelection();
    this.editing.set(false);
    this.crud.loadLayout(room);
  }

  isPending(seat: SeatTemplate): boolean { return this.pendingMerge()?.id === seat.id; }
  pendingLabel(): string | null {
    const p = this.pendingMerge();
    return p ? this.translate.instant('admin.room.pendingMerge', { seat: p.rowLabel + p.seatNumber }) : null;
  }
  disarmPending() { this.editor.disarm(); }
  private warn(key: string) {
    this.toast.createNotification({ type: 'warning', title: this.translate.instant('admin.room.noticeTitle'), message: this.translate.instant(key), position: 'top' });
  }

  onSeatTap(seat: SeatTemplate) {
    if (!this.editing()) return;
    if (this.gesture.consumeSuppressedClick()) { this.editor.lastTap = null; return; }
    const now = Date.now();
    const isDouble = this.editor.lastTap?.id === seat.id && now - this.editor.lastTap.time < 350;
    if (seat.seatType === 'COUPLE') {
      if (this.pendingMerge()) { this.warn('admin.room.nonAdjacent'); this.editor.disarm(); }
      else if (isDouble) { if (this.editor.splitPair(seat)) this.schedulePill(); }
      else { this.editor.togglePair(seat); this.schedulePill(); }
      this.editor.lastTap = isDouble ? null : { id: seat.id, time: now };
      return;
    }
    const pending = this.pendingMerge();
    if (pending && pending.id === seat.id) { this.editor.disarm(); this.editor.lastTap = null; return; }
    this.toggleSelect(seat);
    if (isDouble) {
      this.editor.lastTap = null;
      if (pending) {
        const [a, b] = [pending, seat].sort((x, y) => x.seatNumber - y.seatNumber);
        if (pending.rowLabel === seat.rowLabel && canMerge([a, b])) {
          if (this.editor.mergePair(pending, seat)) this.schedulePill();
          this.tour.advance(1);
        } else {
          this.warn('admin.room.nonAdjacent');
        }
        this.editor.disarm();
      } else {
        this.pendingMerge.set(seat);
      }
      return;
    }
    this.editor.lastTap = { id: seat.id, time: now };
  }

  clearSelection() { this.editor.clearSelection(); this.pillPos.set(null); this.typeListOpen.set(false); }
  onSeatScroll() {
    if (this.selectedCount() === 0) return;
    this.pillHiddenByScroll.set(true);
    if (this.scrollTimer) clearTimeout(this.scrollTimer);
    this.scrollTimer = setTimeout(() => { this.pillHiddenByScroll.set(false); this.schedulePill(); }, 300);
  }
  schedulePill() {
    if (this.selectedCount() === 0) { this.pillPos.set(null); return; }
    requestAnimationFrame(() => this.pillPos.set(computePillPosition(this.layoutPanel()?.nativeElement, this.lastSelectedId())));
  }

  onSeatPointerDown(seat: SeatTemplate, event: PointerEvent) {
    if (!this.editing()) return;
    this.gesture.start(seat, event, (heldSeat) => {
      this.editor.disarm();
      this.editor.lastTap = null;
      if (heldSeat.seatType === 'COUPLE') {
        const partner = this.editor.findPartner(heldSeat);
        this.editor.addSelection(partner ? [heldSeat.id, partner.id] : [heldSeat.id]);
      } else {
        this.editor.addSelection([heldSeat.id]);
      }
      this.schedulePill();
      this.tour.advance(0);
    });
  }
  onSeatPointerMove(event: PointerEvent) { this.gesture.move(event); }
  onSeatPointerUp() { this.gesture.end(); }
  toggleSelect(seat: SeatTemplate) { if (this.editing()) { this.editor.toggleSelect(seat); this.schedulePill(); this.tour.advance(0); } }
  selectRow(rowLabel: string) { if (this.editing()) { this.editor.selectRow(rowLabel); this.schedulePill(); this.tour.advance(0); } }
  applyTypeToSelected(type: SeatTemplateType) {
    if (!this.editing()) return;
    const { merged } = this.editor.applyTypeToSelected(type);
    if (merged) { this.schedulePill(); this.tour.advance(1); }
  }
  canMakeCouple(): boolean { return this.editor.canMakeCouple(); }
  addSeatAt(rowLabel: string, seatNumber: number) { if (this.editing()) this.editor.addSeatAt(this.selectedRoom()?.id ?? 0, rowLabel, seatNumber); }
  openTypeList() {
    if (this.selectionHasCouple()) return;
    if (this.isCoarsePointer()) {
      const drawer = this.drawerService.create<TypeSheetComponent, object, SeatTemplateType | undefined>({
        nzContent: TypeSheetComponent,
        nzContentParams: { coupleAllowed: this.canMakeCouple() },
        nzPlacement: 'bottom',
        nzHeight: 'auto',
        nzClosable: true,
      });
      drawer.afterClose.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((type) => { if (type) this.applyTypeToSelected(type); });
      return;
    }
    this.typeListOpen.set(!this.typeListOpen());
  }
  selectionHasCouple(): boolean { return this.editor.selectionHasCouple(); }
  selectedTemplates(): SeatTemplate[] { return this.editor.selectedTemplates(); }
  deleteSelected() {
    if (!this.editing()) return;
    const seats = this.selectedTemplates();
    if (seats.length === 0) return;
    confirmDelete(this.modalService, this.translate, 'admin.room.deleteSeatsTitle', () => this.editor.removeSeats(seats));
  }
  deleteCellSeats(seats: SeatTemplate[]) { if (this.editing() && seats.length > 0) this.editor.removeSeats(seats); }
  deleteRow(rowLabel: string) { if (this.editing()) this.editor.deleteRow(rowLabel); }
  rowsFull(): boolean { return this.editor.rowsFull(); }
  addRow() { if (this.editing()) this.editor.addRow(this.selectedRoom()?.id ?? 0); }
  cloneRow(rowLabel: string) { if (this.editing()) this.editor.cloneRow(rowLabel); }
  saveLayout() { this.crud.saveLayout(() => { this.tour.advance(2); this.schedulePill(); }); }
  seatClass(seatType: string): string { return seatTypeClass(seatType); }
}
