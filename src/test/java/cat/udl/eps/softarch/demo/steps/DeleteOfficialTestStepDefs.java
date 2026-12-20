package cat.udl.eps.softarch.demo.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

import cat.udl.eps.softarch.demo.domain.AnswerAttempt;
import cat.udl.eps.softarch.demo.domain.Question;
import cat.udl.eps.softarch.demo.domain.Test;
import cat.udl.eps.softarch.demo.domain.TestAttempt;
import cat.udl.eps.softarch.demo.repository.AnswerAttemptRepository;
import cat.udl.eps.softarch.demo.repository.AnswerOptionRepository;
import cat.udl.eps.softarch.demo.repository.QuestionRepository;
import cat.udl.eps.softarch.demo.repository.TestAttemptRepository;
import cat.udl.eps.softarch.demo.repository.TestRepository;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

public class DeleteOfficialTestStepDefs {
    private final StepDefs stepDefs;
    private final TestRepository testRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final TestAttemptRepository testAttemptRepository;
    private final AnswerAttemptRepository answerAttemptRepository;
    private final UserRepository userRepository;

    public DeleteOfficialTestStepDefs(StepDefs stepDefs, TestRepository testRepository,
                                      QuestionRepository questionRepository,
                                      AnswerOptionRepository answerOptionRepository,
                                      TestAttemptRepository testAttemptRepository,
                                      AnswerAttemptRepository answerAttemptRepository,
                                      UserRepository userRepository) {
        this.stepDefs = stepDefs;
        this.testRepository = testRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.testAttemptRepository = testAttemptRepository;
        this.answerAttemptRepository = answerAttemptRepository;
        this.userRepository = userRepository;
    }

    // A validation attempt with an answer, as left by an administrator before publishing (US-ADM-16)
    @Given("The administrator has validated the test {string} by taking it")
    public void theAdministratorHasValidated(String title) {
        Test test = testRepository.findByTitle(title).getFirst();
        TestAttempt attempt = new TestAttempt();
        attempt.setTest(test);
        attempt.setUser(userRepository.findByUsername("admin").orElseThrow());
        attempt.setAttemptType(TestAttempt.AttemptType.VALIDATION);
        attempt.setStatus(TestAttempt.Status.SUBMITTED);
        attempt = testAttemptRepository.save(attempt);

        Question question = questionRepository.listByTestId(test.getId()).getFirst();
        AnswerAttempt answer = new AnswerAttempt();
        answer.setAttempt(attempt);
        answer.setQuestion(question);
        answer.setSelectedOption(answerOptionRepository.listByTestId(test.getId()).getFirst());
        answerAttemptRepository.save(answer);
    }

    @When("I delete the official test {string} with confirmation {string}")
    public void iDeleteTheOfficialTest(String title, String confirmed) throws Throwable {
        stepDefs.result = stepDefs.mockMvc.perform(
                delete(testRepository.findByTitle(title).getFirst().getUri())
                        .queryParam("confirmed", confirmed)
                        .with(AuthenticationStepDefs.authenticate()))
                .andDo(print());
    }

    @And("The test {string} still exists")
    public void theTestStillExists(String title) {
        assertEquals(1, testRepository.findByTitle(title).size());
    }

    @And("The official test {string} is gone with its validation attempts")
    public void theOfficialTestIsGone(String title) {
        assertEquals(0, testRepository.findByTitle(title).size());
        for (TestAttempt attempt : testAttemptRepository.findAll()) {
            assertEquals(false, attempt.getTest() != null && title.equals(attempt.getTest().getTitle()));
        }
    }
}
