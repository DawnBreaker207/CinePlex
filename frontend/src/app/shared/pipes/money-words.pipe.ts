import { Pipe, PipeTransform } from '@angular/core';

const UNITS = ['', 'nghìn', 'triệu', 'tỷ', 'nghìn tỷ', 'triệu tỷ'];
const DIGITS = ['không', 'một', 'hai', 'ba', 'bốn', 'năm', 'sáu', 'bảy', 'tám', 'chín'];

function readTriple(n: number, full: boolean): string {
  const tram = Math.floor(n / 100);
  const chuc = Math.floor((n % 100) / 10);
  const donvi = n % 10;
  const parts: string[] = [];

  if (tram > 0 || full) {
    parts.push(`${DIGITS[tram]} trăm`);
  }

  if (chuc > 1) {
    parts.push(`${DIGITS[chuc]} mươi`);
    if (donvi === 1) parts.push('mốt');
    else if (donvi === 5) parts.push('lăm');
    else if (donvi > 0) parts.push(DIGITS[donvi]);
  } else if (chuc === 1) {
    parts.push('mười');
    if (donvi === 5) parts.push('lăm');
    else if (donvi > 0) parts.push(DIGITS[donvi]);
  } else if (donvi > 0) {
    if (tram > 0 || full) parts.push('lẻ');
    parts.push(DIGITS[donvi]);
  }

  return parts.join(' ');
}

/**
 * Pipe converting Vietnamese currency amount into formal words.
 * Example: 240000 | moneyWords -> "Hai trăm bốn mươi nghìn đồng"
 */
@Pipe({
  name: 'moneyWords',
  standalone: true,
})
export class MoneyWordsPipe implements PipeTransform {
  transform(value: number | null | undefined): string {
    if (value == null || !Number.isFinite(value) || value < 0) return '';
    if (value === 0) return 'Không đồng';

    const groups: number[] = [];
    let rest = Math.floor(value);

    while (rest > 0) {
      groups.push(rest % 1000);
      rest = Math.floor(rest / 1000);
    }

    const parts: string[] = [];
    for (let i = groups.length - 1; i >= 0; i--) {
      if (groups[i] === 0) continue;
      const full = i < groups.length - 1;
      parts.push(`${readTriple(groups[i], full)} ${UNITS[i]}`.trim());
    }

    const sentence = parts.join(' ').trim();
    if (!sentence) return 'Không đồng';

    return sentence.charAt(0).toUpperCase() + sentence.slice(1) + ' đồng';
  }
}
