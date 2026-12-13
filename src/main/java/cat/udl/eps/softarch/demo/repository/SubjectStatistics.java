package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Subject;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

public record SubjectStatistics(
        long testCount,
        long attemptCount,
        long participatingStudents,
        Double averageScore,
        List<ScoreCount> officialScoreDistribution) {

    public SubjectStatistics(long testCount, long attemptCount, long participatingStudents,
                             Double averageScore, String scoreCounts) {
        this(testCount, attemptCount, participatingStudents, averageScore, parseDistribution(scoreCounts));
    }

    public static Long requireSubjectId(Subject subject) {
        if (subject == null || subject.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a subject URI");
        }
        return subject.getId();
    }

    private static List<ScoreCount> parseDistribution(String scoreCounts) {
        if (scoreCounts == null) {
            return List.of();
        }
        return List.of(JsonMapper.shared().readValue(scoreCounts, ScoreCount[].class));
    }

    public record ScoreCount(int score, long count) {}
}
