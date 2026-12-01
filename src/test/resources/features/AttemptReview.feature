@us-est-44
Feature: Review the questions of a submitted attempt
  In order to understand my final result
  As a user who submitted a test
  I want to see which questions I answered correctly, incorrectly or left unanswered

  # Zero-point questions are marked with scored=false in the same review
  Scenario: The review marks each question as it was when the attempt started
    Given a published CUSTOM scoring test
    And a student starts and answers a scoring attempt
    When the scoring test is changed before submission
    And the student submits the scoring attempt
    And the student opens the review of the scoring attempt
    Then The response code is 200
    And the review marks question 1 as "CORRECT" with 2 points awarded of 2
    And the review marks question 2 as "INCORRECT" with 0 points awarded of 3
    And the review marks question 3 as "UNANSWERED" with 0 points awarded of 3
    And the review shows "Correct" as the correct answer of question 2
    When the student opens the review of the scoring attempt filtered by "UNANSWERED"
    Then the review lists only question 3
