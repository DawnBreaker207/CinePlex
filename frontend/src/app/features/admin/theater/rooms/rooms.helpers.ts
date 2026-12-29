export interface RoomSortItem {
  name: string;
}

export function naturalRoomSort<T extends RoomSortItem>(rooms: T[]): T[] {
  return [...rooms].sort((a, b) =>
    (a.name ?? '').localeCompare(b.name ?? '', 'vi', { numeric: true, sensitivity: 'base' }),
  );
}
