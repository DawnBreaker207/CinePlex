import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { NzTableModule } from 'ng-zorro-antd/table';

export interface DataTableColumn {
  key: string;
  label: string;
}

@Component({
  selector: 'app-data-table',
  imports: [NzTableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nz-table
      [nzData]="rows()"
      [nzLoading]="loading()"
      [nzTotal]="total()"
      [nzPageIndex]="pageIndex()"
      [nzPageSize]="pageSize()"
      [nzFrontPagination]="false"
      (nzPageIndexChange)="pageChange.emit($event)"
      nzSize="middle"
    >
      <thead>
        <tr>
          @for (col of columns(); track col.key) {
            <th>{{ col.label }}</th>
          }
        </tr>
      </thead>
      <tbody>
        <ng-content />
      </tbody>
    </nz-table>
  `,
})
export class DataTableComponent<T extends Record<string, unknown> = Record<string, unknown>> {
  readonly rows = input<T[]>([]);
  readonly columns = input<DataTableColumn[]>([]);
  readonly loading = input(false);
  readonly total = input(0);
  readonly pageIndex = input(1);
  readonly pageSize = input(10);
  readonly pageChange = output<number>();
}
