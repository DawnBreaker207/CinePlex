package com.dawn.report.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardExtendedResponse {

    private List<ChannelPoint> channels;
    private List<PaymentStatusPoint> paymentStatuses;
    private List<TicketComboPoint> ticketVsCombo;
    private List<TopComboPoint> topCombos;
    private List<PeakHourCell> peakHours;
    private List<GenreRevenuePoint> genreRevenues;
    private List<SeatTypePoint> seatTypes;
    private List<CashflowTrendPoint> cashflowTrend;

    public record ChannelPoint(String channel, long orders, double revenue) {}

    public record PaymentStatusPoint(String status, long count, double amount) {}

    public record TicketComboPoint(LocalDate date, double ticketRevenue, double comboRevenue) {}

    public record TopComboPoint(String comboName, long quantitySold, double revenue) {}

    public record PeakHourCell(int dayOfWeek, int hourSlot, long ticketsSold) {}

    public record GenreRevenuePoint(String genreName, long ticketsSold, double revenue) {}

    public record SeatTypePoint(String seatType, long ticketsSold, double revenue) {}

    public record CashflowTrendPoint(
            LocalDate shiftDate,
            double cashAmount,
            double cardAmount,
            double transferAmount,
            double refundAmount,
            double cashVariance
    ) {}
}
