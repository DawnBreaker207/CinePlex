package com.dawn.ai.ml;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Pure-Java StandardScaler + K-Means++ customer segmentation clusterer
 * (adapted from Auction's BidderBehaviorClusterer, zero external ML libraries).
 */
@Component
public class CustomerDemandClusterer {

    private static final int MAX_ITERATIONS = 50;
    private static final long SEED = 42L;

    public record CustomerFeature(Long userId, double bookings90d, double avgSpend,
                                  double weekendShare, double voucherShare) {}

    public record SegmentSummary(String segment, int count, double avgBookings90d,
                                 double avgSpend, double avgWeekendShare, double avgVoucherShare) {}

    public List<SegmentSummary> cluster(List<CustomerFeature> customers, int k) {
        if (customers == null || customers.isEmpty()) {
            return List.of();
        }
        int clusters = Math.max(1, Math.min(k, customers.size()));
        int dim = 4;

        double[][] raw = new double[customers.size()][dim];
        for (int i = 0; i < customers.size(); i++) {
            CustomerFeature c = customers.get(i);
            raw[i] = new double[]{c.bookings90d(), c.avgSpend(), c.weekendShare(), c.voucherShare()};
        }

        double[] mean = new double[dim];
        double[] std = new double[dim];
        for (double[] row : raw) {
            for (int d = 0; d < dim; d++) mean[d] += row[d];
        }
        for (int d = 0; d < dim; d++) mean[d] /= raw.length;
        for (double[] row : raw) {
            for (int d = 0; d < dim; d++) std[d] += Math.pow(row[d] - mean[d], 2);
        }
        for (int d = 0; d < dim; d++) {
            double variance = std[d] / raw.length;
            std[d] = variance > 1e-9 ? Math.sqrt(variance) : 1.0;
        }

        double[][] scaled = new double[raw.length][dim];
        for (int i = 0; i < raw.length; i++) {
            for (int d = 0; d < dim; d++) scaled[i][d] = (raw[i][d] - mean[d]) / std[d];
        }

        double[][] centroids = initKMeansPlusPlus(scaled, clusters, new Random(SEED));
        int[] labels = new int[raw.length];
        Arrays.fill(labels, -1);

        for (int iter = 0; iter < MAX_ITERATIONS; iter++) {
            boolean changed = false;
            for (int i = 0; i < scaled.length; i++) {
                int best = nearestCentroid(scaled[i], centroids);
                if (labels[i] != best) {
                    labels[i] = best;
                    changed = true;
                }
            }
            if (!changed) break;

            double[][] sums = new double[clusters][dim];
            int[] counts = new int[clusters];
            for (int i = 0; i < scaled.length; i++) {
                int c = labels[i];
                counts[c]++;
                for (int d = 0; d < dim; d++) sums[c][d] += scaled[i][d];
            }
            for (int c = 0; c < clusters; c++) {
                if (counts[c] > 0) {
                    for (int d = 0; d < dim; d++) centroids[c][d] = sums[c][d] / counts[c];
                }
            }
        }

        double[][] rawSums = new double[clusters][dim];
        int[] counts = new int[clusters];
        for (int i = 0; i < raw.length; i++) {
            int c = labels[i];
            counts[c]++;
            for (int d = 0; d < dim; d++) rawSums[c][d] += raw[i][d];
        }

        List<SegmentSummary> summaries = new ArrayList<>();
        for (int c = 0; c < clusters; c++) {
            if (counts[c] == 0) continue;
            double b = rawSums[c][0] / counts[c];
            double s = rawSums[c][1] / counts[c];
            double w = rawSums[c][2] / counts[c];
            double v = rawSums[c][3] / counts[c];
            summaries.add(new SegmentSummary(labelSegment(b, w, v), counts[c], round(b), round(s), round(w), round(v)));
        }
        return summaries;
    }

    private static String labelSegment(double bookings, double weekendShare, double voucherShare) {
        if (bookings >= 6.0) return "VIP_FREQUENT";
        if (voucherShare >= 0.5) return "DEAL_HUNTER";
        if (weekendShare >= 0.6) return "WEEKEND_REGULAR";
        return "DORMANT";
    }

    private static double[][] initKMeansPlusPlus(double[][] data, int k, Random random) {
        double[][] centroids = new double[k][];
        centroids[0] = data[random.nextInt(data.length)].clone();
        for (int c = 1; c < k; c++) {
            double[] distSq = new double[data.length];
            double total = 0.0;
            for (int i = 0; i < data.length; i++) {
                double min = Double.MAX_VALUE;
                for (int j = 0; j < c; j++) min = Math.min(min, sqDist(data[i], centroids[j]));
                distSq[i] = min;
                total += min;
            }
            if (total <= 0.0) {
                centroids[c] = data[c % data.length].clone();
                continue;
            }
            double r = random.nextDouble() * total;
            double cum = 0.0;
            int chosen = data.length - 1;
            for (int i = 0; i < data.length; i++) {
                cum += distSq[i];
                if (cum >= r) {
                    chosen = i;
                    break;
                }
            }
            centroids[c] = data[chosen].clone();
        }
        return centroids;
    }

    private static int nearestCentroid(double[] point, double[][] centroids) {
        int best = 0;
        double min = sqDist(point, centroids[0]);
        for (int c = 1; c < centroids.length; c++) {
            double d = sqDist(point, centroids[c]);
            if (d < min) {
                min = d;
                best = c;
            }
        }
        return best;
    }

    private static double sqDist(double[] a, double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            double diff = a[i] - b[i];
            sum += diff * diff;
        }
        return sum;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
