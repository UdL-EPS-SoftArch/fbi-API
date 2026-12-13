package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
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
public interface AnswerOptionRepository extends CrudRepository<AnswerOption, Long>, PagingAndSortingRepository<AnswerOption, Long> {

    String VISIBILITY_CLAUSE =
        "o.question.test.author.username = ?#{authentication.name} " +
        "OR (o.question.test.status = 'PUBLISHED' AND o.question.test.isPublic = true " +
        "    AND (o.question.test.testType <> 'CUSTOM' OR o.question.test.author.suspended = false)) " +
        "OR ?#{hasRole('ADMIN')} = true";

    String LINK_VISIBILITY_CLAUSE = VISIBILITY_CLAUSE +
        " OR (o.question.test.testType = 'CUSTOM' AND o.question.test.status = 'PUBLISHED' " +
        "     AND o.question.test.author.suspended = false AND ?#{isAuthenticated()} = true)";

    @Override
    @Query("SELECT o FROM AnswerOption o WHERE " + VISIBILITY_CLAUSE)
    Page<AnswerOption> findAll(Pageable pageable);

    @Override
    @Query("SELECT o FROM AnswerOption o WHERE o.id = :id AND (" + LINK_VISIBILITY_CLAUSE + ")")
    Optional<AnswerOption> findById(@Param("id") Long id);

    @Query("SELECT o FROM AnswerOption o WHERE o.question = :question AND (" + LINK_VISIBILITY_CLAUSE + ") ORDER BY o.orderIndex")
    Page<AnswerOption> findByQuestion(@Param("question") Question question, Pageable pageable);

    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AnswerOption o WHERE o.question.id = :questionId")
    void deleteForQuestion(@Param("questionId") Long questionId);

    /** Unmarks every other correct option of the question, so it keeps a single correct answer (US-EST-18). */
    @RestResource(exported = false)
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("UPDATE AnswerOption o SET o.isCorrect = false, o.version = o.version + 1 " +
           "WHERE o.question.id = :questionId AND o.id <> :keepId AND o.isCorrect = true")
    void unmarkOtherCorrectOptions(@Param("questionId") Long questionId, @Param("keepId") Long keepId);

    /** Values as stored in the database (never the entity merged with the request body). */
    @RestResource(exported = false)
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AnswerOption o WHERE o.question.id IN (SELECT q.id FROM Question q WHERE q.test = :test)")
    void deleteAllOfTest(@Param("test") Test test);

    interface OptionSnapshot {
        Long getPersistenceVersion();

        Long getQuestionId();

        Long getTestId();

        String getTestAuthorUsername();

        Test.TestType getTestType();

        String getOptionText();

        Boolean getIsCorrect();

        Integer getOrderIndex();
    }

    @RestResource(exported = false)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Query("SELECT o.version AS persistenceVersion, q.id AS questionId, t.id AS testId, " +
           "au.username AS testAuthorUsername, t.testType AS testType, " +
           "o.optionText AS optionText, o.isCorrect AS isCorrect, o.orderIndex AS orderIndex " +
           "FROM AnswerOption o JOIN o.question q JOIN q.test t LEFT JOIN t.author au WHERE o.id = :id")
    Optional<OptionSnapshot> findSnapshotById(@Param("id") Long id);

    /** All the options of a question in the order defined by the author, without visibility filters. */
    @RestResource(exported = false)
    @Query("SELECT o FROM AnswerOption o WHERE o.question.id = :questionId ORDER BY o.orderIndex, o.id")
    List<AnswerOption> listByQuestionId(@Param("questionId") Long questionId);

    @RestResource(exported = false)
    @Query("SELECT COUNT(o) FROM AnswerOption o WHERE o.question.id = :questionId")
    long countByQuestionId(@Param("questionId") Long questionId);

    @RestResource(exported = false)
    @Query("SELECT COALESCE(MAX(o.orderIndex), -1) FROM AnswerOption o WHERE o.question.id = :questionId")
    Integer maxOrderIndex(@Param("questionId") Long questionId);

    /** Whether another option of the question already has this text, ignoring case and surrounding blanks. */
    @RestResource(exported = false)
    @Query("SELECT COUNT(o) > 0 FROM AnswerOption o WHERE o.question.id = :questionId " +
           "AND LOWER(TRIM(o.optionText)) = LOWER(TRIM(:text)) AND (:excludedId IS NULL OR o.id <> :excludedId)")
    boolean existsDuplicate(@Param("questionId") Long questionId, @Param("text") String text,
                            @Param("excludedId") Long excludedId);

    @RestResource(exported = false)
    boolean existsByIdAndQuestionId(Long id, Long questionId);

    /** Correct options of every question of a test, without visibility filters (server-side grading). */
    @RestResource(exported = false)
    @Query("SELECT o FROM AnswerOption o JOIN FETCH o.question q WHERE q.test.id = :testId AND o.isCorrect = true")
    List<AnswerOption> listCorrectByTestId(@Param("testId") Long testId);

    /** All the options of a test, without visibility filters (attempt snapshots and reviews). */
    @RestResource(exported = false)
    @Query("SELECT o FROM AnswerOption o JOIN FETCH o.question q WHERE q.test.id = :testId " +
           "ORDER BY q.id, o.orderIndex, o.id")
    List<AnswerOption> listByTestId(@Param("testId") Long testId);
}
