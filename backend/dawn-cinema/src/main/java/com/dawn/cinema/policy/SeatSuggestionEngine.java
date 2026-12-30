package com.dawn.cinema.policy;

import com.dawn.cinema.dto.response.SeatResponse;
import com.dawn.common.core.constant.SeatStatus;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure, zero-I/O adjacent seat suggestion and orphan-seat gap detector (BL-12).
 * Prefers contiguous blocks near the center row/column that do not leave a single stranded seat.
 */
public final class SeatSuggestionEngine {

    private static final Pattern SEAT_LABEL = Pattern.compile("^([A-Za-z]+)(\\d+)$");

    private SeatSuggestionEngine() {
    }

    public record SeatSuggestion(
            String row,
            List<Long> seatIds,
            List<String> seatNumbers,
            boolean leavesOrphanSeat,
            int score
    ) {
    }

    private record ParsedSeat(SeatResponse seat, String row, int col) {
        boolean isAvailable() {
            return seat.getStatus() == SeatStatus.AVAILABLE;
        }
    }

    public static List<SeatSuggestion> suggest(List<SeatResponse> seats, int count, int maxSuggestions) {
        if (seats == null || seats.isEmpty() || count <= 0 || maxSuggestions <= 0) {
            return List.of();
        }
        Map<String, List<ParsedSeat>> byRow = new TreeMap<>();
        int maxCol = 0;
        for (SeatResponse seat : seats) {
            if (seat.getSeatNumber() == null) continue;
            Matcher m = SEAT_LABEL.matcher(seat.getSeatNumber().trim());
            if (!m.matches()) continue;
            String row = m.group(1).toUpperCase(Locale.ROOT);
            int col = Integer.parseInt(m.group(2));
            maxCol = Math.max(maxCol, col);
            byRow.computeIfAbsent(row, k -> new ArrayList<>()).add(new ParsedSeat(seat, row, col));
        }
        if (byRow.isEmpty()) {
            return List.of();
        }
        List<String> rows = new ArrayList<>(byRow.keySet());
        double idealRow = (rows.size() - 1) * 0.6;
        double idealCol = (maxCol + 1) / 2.0;

        List<SeatSuggestion> candidates = new ArrayList<>();
        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            String row = rows.get(rIdx);
            List<ParsedSeat> rowSeats = byRow.get(row);
            rowSeats.sort(Comparator.comparingInt(ParsedSeat::col));
            Map<Integer, ParsedSeat> colMap = new HashMap<>();
            for (ParsedSeat ps : rowSeats) {
                colMap.put(ps.col(), ps);
            }
            for (int i = 0; i <= rowSeats.size() - count; i++) {
                List<ParsedSeat> block = new ArrayList<>(count);
                boolean contiguous = true;
                for (int k = 0; k < count; k++) {
                    ParsedSeat candidate = rowSeats.get(i + k);
                    if (!candidate.isAvailable()) {
                        contiguous = false;
                        break;
                    }
                    if (k > 0 && candidate.col() != rowSeats.get(i + k - 1).col() + 1) {
                        contiguous = false;
                        break;
                    }
                    block.add(candidate);
                }
                if (!contiguous) continue;

                int firstCol = block.getFirst().col();
                int lastCol = block.getLast().col();
                boolean leavesOrphan = createsOrphanGap(colMap, firstCol, lastCol);
                double blockCenter = (firstCol + lastCol) / 2.0;
                int score = (int) Math.round(
                        1000
                                - Math.abs(rIdx - idealRow) * 40
                                - Math.abs(blockCenter - idealCol) * 15
                                - (leavesOrphan ? 250 : 0)
                );
                candidates.add(new SeatSuggestion(
                        row,
                        block.stream().map(ps -> ps.seat().getId()).toList(),
                        block.stream().map(ps -> ps.seat().getSeatNumber()).toList(),
                        leavesOrphan,
                        score
                ));
            }
        }
        candidates.sort(Comparator.comparingInt(SeatSuggestion::score).reversed());
        return candidates.size() <= maxSuggestions ? candidates : candidates.subList(0, maxSuggestions);
    }

    private static boolean createsOrphanGap(Map<Integer, ParsedSeat> colMap, int firstCol, int lastCol) {
        return isSingleIsolatedAvailable(colMap, firstCol - 1, firstCol - 2)
                || isSingleIsolatedAvailable(colMap, lastCol + 1, lastCol + 2);
    }

    private static boolean isSingleIsolatedAvailable(Map<Integer, ParsedSeat> colMap, int adjCol, int beyondCol) {
        ParsedSeat adj = colMap.get(adjCol);
        if (adj == null || !adj.isAvailable()) {
            return false;
        }
        ParsedSeat beyond = colMap.get(beyondCol);
        return beyond == null || !beyond.isAvailable();
    }
}
