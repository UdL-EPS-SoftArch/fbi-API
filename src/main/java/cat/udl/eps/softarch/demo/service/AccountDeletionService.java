package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionReorderRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.ReportRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Self-service account deletion (US-EST-48). The account row is kept, anonymized, because attempts,
 * leaderboard entries and reports must survive (History integrity): personal data is erased, sessions
 * and tokens are removed so the user is logged out, and the account is shown as "Deleted user".
 */
@Service
public class AccountDeletionService {
    private final UserRepository users;
    private final TestRepository tests;
    private final TestAttemptRepository attempts;
    private final ReportRepository reports;
    private final QuestionReorderRepository reorders;
    private final AnswerOptionRepository options;
    private final QuestionRepository questions;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    public AccountDeletionService(UserRepository users, TestRepository tests, TestAttemptRepository attempts,
                                  ReportRepository reports, QuestionReorderRepository reorders,
                                  AnswerOptionRepository options, QuestionRepository questions,
                                  PasswordEncoder encoder, JdbcTemplate jdbc) {
        this.users = users;
        this.tests = tests;
        this.attempts = attempts;
        this.reports = reports;
        this.reorders = reorders;
        this.options = options;
        this.questions = questions;
        this.encoder = encoder;
        this.jdbc = jdbc;
    }

    @Transactional
    public void deleteCurrentAccount(String password) {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = users.findByUsernameForUpdate(username).orElseThrow();
        if (password == null || password.isBlank() || !encoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password is incorrect");
        }
        if (user.getRole() == User.Role.ADMIN && users.findActiveAdministratorsForUpdate().size() <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The last administrator cannot delete their account");
        }
        removeCustomTests(user);
        removePersonalRecords(user);
        anonymize(user);
        users.save(user);
    }

    // As when the author deletes a test (US-EST-40): unattempted tests go, the rest become private
    private void removeCustomTests(User user) {
        for (Test test : tests.findByAuthorIdAndTestType(user.getId(), Test.TestType.CUSTOM)) {
            if (attempts.countByTest(test) > 0 || reports.existsAboutTest(test)) {
                test.setIsPublic(false);
                tests.save(test);
                continue;
            }
            reorders.deleteAllOfTest(test);
            options.deleteAllOfTest(test);
            questions.deleteAllOfTest(test);
            jdbc.update("DELETE FROM test_preview WHERE test_id = ?", test.getId());
            jdbc.update("DELETE FROM test_validation WHERE test_id = ?", test.getId());
            tests.delete(test);
        }
    }

    // Logging out means removing the sessions; badges and notifications are part of the personal profile
    private void removePersonalRecords(User user) {
        jdbc.update("DELETE FROM session_token WHERE user_id = ?", user.getId());
        jdbc.update("DELETE FROM password_reset_token WHERE user_id = ?", user.getId());
        jdbc.update("DELETE FROM email_verification_token WHERE user_id = ?", user.getId());
        jdbc.update("DELETE FROM notification WHERE recipient_id = ?", user.getId());
        jdbc.update("DELETE FROM user_badge WHERE user_id = ?", user.getId());
    }

    private void anonymize(User user) {
        String placeholder = "deleted-user-" + user.getId();
        user.setUsername(placeholder);
        user.setEmail(placeholder + "@deleted.invalid");
        user.setPassword(encoder.encode(UUID.randomUUID().toString()));
        user.setPasswordReset(false);
        user.setFullName(null);
        user.setShowFullName(false);
        user.setShowEmail(false);
        user.setProfilePicture(null);
        user.setBio(null);
        user.setBirthDate(null);
        user.setReturnTo(null);
        user.setProfilePublic(false);
        user.setDeletedAt(Instant.now());
    }
}
