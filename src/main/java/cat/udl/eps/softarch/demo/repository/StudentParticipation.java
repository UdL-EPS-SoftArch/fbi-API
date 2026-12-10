package cat.udl.eps.softarch.demo.repository;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public record StudentParticipation(List<TestParticipation> tests) {
    private static final JsonMapper MAPPER = JsonMapper.shared();

    public StudentParticipation(String aggregatedRows, boolean byUniqueStudents, boolean ascending) {
        this(rank(aggregatedRows, byUniqueStudents, ascending));
    }

    public static boolean byUniqueStudents(String orderBy) {
        return switch (Objects.requireNonNullElse(orderBy, "attempts")) {
            case "attempts" -> false;
            case "uniqueStudents" -> true;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use attempts or uniqueStudents for orderBy");
        };
    }

    public static boolean ascending(String direction) {
        return switch (Objects.requireNonNullElse(direction, "desc")) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use asc or desc for direction");
        };
    }

    private static List<TestParticipation> rank(String aggregatedRows, boolean byUniqueStudents, boolean ascending) {
        if (aggregatedRows == null) {
            return List.of();
        }
        Comparator<TestParticipation> byMetric = byUniqueStudents
                ? Comparator.comparingLong(TestParticipation::uniqueStudents)
                : Comparator.comparingLong(TestParticipation::attempts);
        Comparator<TestParticipation> ranking = ascending ? byMetric : byMetric.reversed();
        TestParticipation[] rows = MAPPER.readValue(aggregatedRows, TestParticipation[].class);
        return Arrays.stream(rows).sorted(ranking.thenComparingLong(TestParticipation::testId)).toList();
    }

    public record TestParticipation(long testId, String title, long attempts, long uniqueStudents) {}
}
