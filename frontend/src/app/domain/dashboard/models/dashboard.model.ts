import { FilterDate } from '@core/models/common.model';

export type DashboardQuery = FilterDate;

export interface DashboardMetrics {
  totalRevenue: number;
  ticketsSold: number;
  activeTheaters: number;
  seatUtilization: number;
}

export interface PaymentDistribution {
  method: string;
  amount: number;
}

export interface TopMovie {
  movieName: string;
  ticketSold: number;
  revenue: number;
}

export interface TopTheater {
  theaterName: string;
  ticketsSold: number;
  totalRevenue: number;
}

export interface RevenuePoint {
  date: Date;
  revenue: number;
}

export interface Operation {
  id: string;
  type: 'FAILED_PAYMENT' | 'REFUND_REQUEST';
  title: string;
  detail: string;
  amount?: number;
  method?: string;
  time: string;
}

export interface OperationAction {
  id: string;
  type: Operation['type'];
  action: 'retry' | 'approve' | 'reject';
  method?: string;
}

export interface DashboardSummary {
  metrics: DashboardMetrics;
  revenues: RevenuePoint[];
  movies: TopMovie[];
  theaters: TopTheater[];
  payments: PaymentDistribution[];
}

export interface DailyForecast {
  date: Date;
  dayOfWeek: string;
  projectedRevenue: number;
  sampleDays: number;
}

export interface ChannelPoint {
  channel: string;
  orders: number;
  revenue: number;
}

export interface PaymentStatusPoint {
  status: string;
  count: number;
  amount: number;
}

export interface TicketComboPoint {
  date: string;
  ticketRevenue: number;
  comboRevenue: number;
}

export interface TopComboPoint {
  comboName: string;
  quantitySold: number;
  revenue: number;
}

export interface PeakHourCell {
  dayOfWeek: number;
  hourSlot: number;
  ticketsSold: number;
}

export interface GenreRevenuePoint {
  genreName: string;
  ticketsSold: number;
  revenue: number;
}

export interface SeatTypePoint {
  seatType: string;
  ticketsSold: number;
  revenue: number;
}

export interface CashflowTrendPoint {
  shiftDate: string;
  cashAmount: number;
  cardAmount: number;
  transferAmount: number;
  refundAmount: number;
  cashVariance: number;
}

export interface DashboardExtended {
  channels: ChannelPoint[];
  paymentStatuses: PaymentStatusPoint[];
  ticketVsCombo: TicketComboPoint[];
  topCombos: TopComboPoint[];
  peakHours: PeakHourCell[];
  genreRevenues: GenreRevenuePoint[];
  seatTypes: SeatTypePoint[];
  cashflowTrend: CashflowTrendPoint[];
}
