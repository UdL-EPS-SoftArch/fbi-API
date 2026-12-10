package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Administrators can see all answer keys. Students can see the keys of custom tests they authored.
 */
@Component("answerKeyVisibility")
public class AnswerKeyVisibility {

    public Boolean isCorrectFor(AnswerOption option) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof User user)) {
            return null;
        }
        if (user.getRole() == User.Role.ADMIN) {
            return option.getIsCorrect();
        }
        Test test = option.getQuestion() == null ? null : option.getQuestion().getTest();
        if (test != null && test.getTestType() == Test.TestType.CUSTOM && test.getAuthor() != null
                && user.getUsername().equals(test.getAuthor().getUsername())) {
            return option.getIsCorrect();
        }
        return null;
    }
}
