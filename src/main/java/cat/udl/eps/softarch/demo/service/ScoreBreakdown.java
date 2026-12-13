package cat.udl.eps.softarch.demo.service;

import java.util.List;

/**
 * Private breakdown of a student's ranking totals for the current period (US-EST-36): per subject,
 * the official tests that contribute with their counted score, and how the subject totals add up
 * to the global total.
 */
public record ScoreBreakdown(List<SubjectScore> subjects, int globalTotal) {

    public record SubjectScore(Long subjectId, String subjectName, List<TestScore> tests, int total) {
    }

    /** counting is false for a withdrawn official test: it is listed, but contributes nothing (US-COM-11). */
    public record TestScore(Long testId, String title, int countedScore, boolean counting) {
    }
}
