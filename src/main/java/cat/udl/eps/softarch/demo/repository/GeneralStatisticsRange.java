package cat.udl.eps.softarch.demo.repository;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

public record GeneralStatisticsRange(LocalDate from, LocalDate to) {
    public static GeneralStatisticsRange parseOptional(String from, String to) {
        return from == null && to == null ? null : parse(from, to);
    }

    public static GeneralStatisticsRange parse(String from, String to) {
        if (from == null || to == null || from.length() != 10 || to.length() != 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use YYYY-MM-DD for both from and to");
        }

        LocalDate firstDay;
        LocalDate lastDay;
        try {
            firstDay = LocalDate.parse(from);
            lastDay = LocalDate.parse(to);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use valid dates for from and to", exception);
        }
        if (firstDay.isAfter(lastDay)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must be on or before to");
        }
        return new GeneralStatisticsRange(firstDay, lastDay);
    }

    public Instant start() {
        return from.atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    public Instant endExclusive() {
        return to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    public Instant activeSince(int days) {
        LocalDate windowStart = to.minusDays(days - 1L);
        return (windowStart.isBefore(from) ? from : windowStart).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
}
