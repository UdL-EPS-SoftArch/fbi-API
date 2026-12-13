package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@RepositoryRestResource
public interface QuestionRepository extends CrudRepository<Question, Long>, PagingAndSortingRepository<Question, Long> {

    // The author is joined with LEFT JOIN, as in TestRepository: a path like q.test.author.username
    // is an implicit INNER JOIN that hides the questions of tests without author (Sprint 1 review)
    String FROM_QUESTIONS = "SELECT q FROM Question q JOIN q.test t LEFT JOIN t.author au WHERE ";

    // Questions are visible to the test author, admins, and when the test is published and public
    String VISIBILITY_CLAUSE =
        "au.username = ?#{authentication.name} " +
        "OR (t.status = 'PUBLISHED' AND t.isPublic = true " +
        "    AND (t.testType <> 'CUSTOM' OR au.suspended = false)) " +
        "OR ?#{hasRole('ADMIN')} = true";

    String LINK_VISIBILITY_CLAUSE = VISIBILITY_CLAUSE +
        " OR (t.testType = 'CUSTOM' AND t.status = 'PUBLISHED' " +
        "     AND au.suspended = false AND ?#{isAuthenticated()} = true)";

    @Override
    @Query(FROM_QUESTIONS + VISIBILITY_CLAUSE)
    Page<Question> findAll(Pageable pageable);

    @Override
    @Query(FROM_QUESTIONS + "q.id = :id AND (" + LINK_VISIBILITY_CLAUSE + ")")
    Optional<Question> findById(@Param("id") Long id);

    @Query(FROM_QUESTIONS + "t = :test AND (" + LINK_VISIBILITY_CLAUSE + ") ORDER BY q.orderIndex")
    Page<Question> findByTest(@Param("test") Test test, Pageable pageable);

    @RestResource(path = "incompleteForPreview", rel = "incompleteForPreview")
    @Query(FROM_QUESTIONS + "t.id = :testId AND t.status = 'DRAFT' " +
           "AND (au.username = ?#{authentication.name} OR ?#{hasRole('ADMIN')} = true) " +
           "AND ((SELECT COUNT(o) FROM AnswerOption o WHERE o.question = q) < 2 " +
           "OR (SELECT COUNT(o) FROM AnswerOption o WHERE o.question = q AND o.isCorrect = true) <> 1) " +
           "ORDER BY q.orderIndex, q.id")
    List<Question> findIncompleteForPreview(@Param("testId") Long testId);

    /** Values as stored in the database (never the entity merged with the request body). */
    interface QuestionSnapshot {
        Long getTestId();

        String getTestAuthorUsername();

        Test.TestType getTestType();

        String getQuestionText();

        Question.QuestionType getQuestionType();

        Integer getScore();
    }

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT t.id AS testId, au.username AS testAuthorUsername, t.testType AS testType, q.questionText AS questionText, " +
           "q.questionType AS questionType, q.score AS score " +
           "FROM Question q JOIN q.test t LEFT JOIN t.author au WHERE q.id = :id")
    Optional<QuestionSnapshot> findSnapshotById(@Param("id") Long id);

    @RestResource(exported = false)
    @Query("SELECT COALESCE(MAX(q.orderIndex), -1) FROM Question q WHERE q.test.id = :testId")
    Integer maxOrderIndex(@Param("testId") Long testId);

    /** Sum of the question scores of a test: its maximum score (2.4.3). */
    @RestResource(exported = false)
    @Query("SELECT COALESCE(SUM(q.score), 0) FROM Question q WHERE q.test.id = :testId "
            + "AND COALESCE(q.annulled, false) = false")
    Long sumScoresByTestId(@Param("testId") Long testId);

    /** Number of options and of correct options of each question of a test (publication checks, 2.4.4). */
    /** Number of questions of a test, shown in the catalog (US-COM-03); internal use only. */
    @RestResource(exported = false)
    long countByTestId(Long testId);

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Question q WHERE q.test = :test")
    void deleteAllOfTest(@Param("test") Test test);

    interface QuestionOptionStats {
        Long getQuestionId();
        Long getOptionCount();
        Long getCorrectCount();
    }

    @RestResource(exported = false)
    @Query("SELECT q.id AS questionId, COUNT(o.id) AS optionCount, " +
           "COALESCE(SUM(CASE WHEN o.isCorrect = true THEN 1 ELSE 0 END), 0) AS correctCount " +
           "FROM Question q LEFT JOIN AnswerOption o ON o.question = q " +
           "WHERE q.test.id = :testId GROUP BY q.id ORDER BY q.id")
    List<QuestionOptionStats> listOptionStatsByTestId(@Param("testId") Long testId);

    /** All the questions of a test, without visibility filters (server-side grading). */
    @RestResource(exported = false)
    @Query("SELECT q FROM Question q WHERE q.test.id = :testId ORDER BY q.orderIndex, q.id")
    List<Question> listByTestId(@Param("testId") Long testId);
}
