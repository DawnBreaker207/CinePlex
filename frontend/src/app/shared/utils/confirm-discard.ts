import { NzModalService } from 'ng-zorro-antd/modal';
import { TranslateService } from '@ngx-translate/core';

/**
 * Shows the standardized unsaved-changes confirmation dialog before closing a dirty form.
 */
export function confirmDiscardChanges(
  modalService: NzModalService,
  translate: TranslateService,
  onConfirm: () => void,
): void {
  modalService.confirm({
    nzTitle: translate.instant('movie.form.unsavedTitle'),
    nzContent: translate.instant('movie.form.unsavedContent'),
    nzOkText: translate.instant('movie.form.discard'),
    nzOkDanger: true,
    nzCancelText: translate.instant('movie.form.keepEditing'),
    nzOnOk: onConfirm,
  });
}
