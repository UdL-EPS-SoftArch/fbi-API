package cat.udl.eps.softarch.demo.repository;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record GeneralStatistics(
        long registeredStudents,
        long activeStudentsLast7Days,
        long activeStudentsLast30Days,
        List<DailyAttemptCount> attemptsPerDay,
        PublishedTestCounts publishedTests) {

    public GeneralStatistics(long firstEpochDay, long endEpochDay, long registeredStudents,
                             long activeStudentsLast7Days, long activeStudentsLast30Days,
                             long publishedOfficial, long publishedCustom, String dailyCounts) {
        this(registeredStudents, activeStudentsLast7Days, activeStudentsLast30Days,
                dailySeries(firstEpochDay, endEpochDay, dailyCounts),
                new PublishedTestCounts(publishedOfficial, publishedCustom));
    }

    private static List<DailyAttemptCount> dailySeries(long firstEpochDay, long endEpochDay, String dailyCounts) {
        // The query returns populated days as epoch-day:count pairs alongside the totals.
        Map<Long, Long> counts = new HashMap<>();
        if (dailyCounts != null) {
            for (String entry : dailyCounts.split(",")) {
                String[] pair = entry.split(":");
                counts.put(Long.parseLong(pair[0]), Long.parseLong(pair[1]));
            }
        }
        return LocalDate.ofEpochDay(firstEpochDay).datesUntil(LocalDate.ofEpochDay(endEpochDay))
                .map(day -> new DailyAttemptCount(day, counts.getOrDefault(day.toEpochDay(), 0L)))
                .toList();
    }

    public record DailyAttemptCount(LocalDate date, long count) {}

    public record PublishedTestCounts(long official, long custom) {}
}
