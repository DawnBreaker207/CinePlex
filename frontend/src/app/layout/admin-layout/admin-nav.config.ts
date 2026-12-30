import { ADMIN_ENTRY_ROLES, MANAGER_ROLES, PRIVILEGED_ROLES } from '@core/constants/enum';

export interface AdminNavItem {
  path: string;
  labelKey: string;
  icon: string;
  roles: readonly string[];
  exact?: boolean;
}

export interface AdminNavGroup {
  id: 'overview' | 'operations' | 'cinema' | 'commercial' | 'system';
  labelKey: string;
  items: AdminNavItem[];
}

export interface CommandExtraItem {
  path: string;
  labelKey: string;
  groupKey: string;
  icon: string;
  roles: readonly string[];
}

export const ADMIN_NAV_GROUPS: AdminNavGroup[] = [
  {
    id: 'overview',
    labelKey: 'sidebar.overview',
    items: [
      {
        path: '/admin/dashboard',
        labelKey: 'sidebar.statistics',
        icon: 'layout-dashboard',
        roles: MANAGER_ROLES,
        exact: true,
      },
    ],
  },
  {
    id: 'operations',
    labelKey: 'sidebar.operations',
    items: [
      {
        path: '/admin/pos',
        labelKey: 'sidebar.pos',
        icon: 'shopping-cart',
        roles: ADMIN_ENTRY_ROLES,
      },
      {
        path: '/admin/reservation',
        labelKey: 'sidebar.bookings',
        icon: 'clipboard-list',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/customers',
        labelKey: 'sidebar.customers',
        icon: 'contact',
        roles: ADMIN_ENTRY_ROLES,
      },
    ],
  },
  {
    id: 'cinema',
    labelKey: 'sidebar.cinema',
    items: [
      {
        path: '/admin/movie',
        labelKey: 'common.movies',
        icon: 'play',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/theater',
        labelKey: 'sidebar.theaters',
        icon: 'building-2',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/showtime',
        labelKey: 'sidebar.showtimes',
        icon: 'calendar',
        roles: MANAGER_ROLES,
      },
    ],
  },
  {
    id: 'commercial',
    labelKey: 'sidebar.commercial',
    items: [
      {
        path: '/admin/pricing',
        labelKey: 'sidebar.pricing',
        icon: 'badge-dollar-sign',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/combos',
        labelKey: 'sidebar.combos',
        icon: 'gift',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/promotions',
        labelKey: 'sidebar.promotions',
        icon: 'tag',
        roles: MANAGER_ROLES,
      },
      {
        path: '/admin/article',
        labelKey: 'sidebar.articles',
        icon: 'file-text',
        roles: ADMIN_ENTRY_ROLES,
      },
    ],
  },
  {
    id: 'system',
    labelKey: 'sidebar.system',
    items: [
      {
        path: '/admin/user',
        labelKey: 'sidebar.accounts',
        icon: 'users',
        roles: PRIVILEGED_ROLES,
      },
      {
        path: '/admin/audit-logs',
        labelKey: 'sidebar.monitoring',
        icon: 'scroll-text',
        roles: PRIVILEGED_ROLES,
      },
    ],
  },
];

/** Secondary tab targets kept searchable in the Ctrl+K Command Palette. */
export const COMMAND_PALETTE_EXTRA_ITEMS: CommandExtraItem[] = [
  { path: '/admin/dashboard?tab=ai', labelKey: 'sidebar.aiInsights', groupKey: 'sidebar.overview', icon: 'sparkles', roles: MANAGER_ROLES },
  { path: '/admin/pos?tab=checkin', labelKey: 'sidebar.checkin', groupKey: 'sidebar.operations', icon: 'scan-line', roles: ADMIN_ENTRY_ROLES },
  { path: '/admin/pos?tab=pickup', labelKey: 'pos.tab.pickup', groupKey: 'sidebar.operations', icon: 'inbox', roles: ADMIN_ENTRY_ROLES },
  { path: '/admin/reservation?tab=refunds', labelKey: 'sidebar.refunds', groupKey: 'sidebar.operations', icon: 'rotate-ccw', roles: PRIVILEGED_ROLES },
  { path: '/admin/promotions', labelKey: 'profile.voucher', groupKey: 'sidebar.commercial', icon: 'tag', roles: MANAGER_ROLES },
  { path: '/admin/promotions?tab=campaigns', labelKey: 'sidebar.campaigns', groupKey: 'sidebar.commercial', icon: 'flame', roles: MANAGER_ROLES },
  { path: '/admin/user?tab=permissions', labelKey: 'sidebar.permissions', groupKey: 'sidebar.system', icon: 'shield-check', roles: PRIVILEGED_ROLES },
  { path: '/admin/audit-logs', labelKey: 'sidebar.audit', groupKey: 'sidebar.system', icon: 'scroll-text', roles: PRIVILEGED_ROLES },
  { path: '/admin/audit-logs?tab=jobs', labelKey: 'sidebar.jobs', groupKey: 'sidebar.system', icon: 'clock', roles: PRIVILEGED_ROLES },
];

export const FOCUS_MODE_PREFIXES = ['/admin/pos'] as const;
