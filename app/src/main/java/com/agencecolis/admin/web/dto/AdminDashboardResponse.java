package com.agencecolis.admin.web.dto;

import java.util.List;
import java.util.Map;

public record AdminDashboardResponse(
        Map<String, Period> periods,
        List<StalledShipment> stalled
) {
    public record Period(
            List<Stat> stats,
            Hero hero,
            List<SeriesPoint> series,
            List<Weekday> weekdays,
            int decisionRate
    ) {
    }

    public record Stat(String label, long value, double delta, long previous, String to) {
    }

    public record Hero(long value, double delta, long previous) {
    }

    public record SeriesPoint(String label, long value) {
    }

    public record Weekday(String label, long value, boolean active) {
    }

    public record StalledShipment(
            String id,
            String code,
            String route,
            String step,
            int stalledDays,
            double weightKg
    ) {
    }
}