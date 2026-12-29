function getCssVar(name: string, fallback: string): string {
  if (typeof document === 'undefined') return fallback;
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || fallback;
}

export const CHART_COLORS = {
  primary: () => getCssVar('--color-primary', '#e11d48'),
  primaryLight: () => getCssVar('--color-primary-light', '#fff1f2'),
  success: () => getCssVar('--color-success', '#16a34a'),
  warning: () => getCssVar('--color-warning', '#d97706'),
  info: () => getCssVar('--color-info', '#2563eb'),
  danger: () => getCssVar('--color-danger', '#dc2626'),
  muted: () => getCssVar('--color-muted', '#64646f'),
  textSecondary: () => getCssVar('--color-text-secondary', '#4f4f59'),
  border: () => getCssVar('--color-border', 'rgba(17, 17, 21, 0.09)'),
};

export const ICON_COLORS = {
  edit: () => getCssVar('--color-success', '#16a34a'),
  delete: () => getCssVar('--color-danger', '#dc2626'),
};
