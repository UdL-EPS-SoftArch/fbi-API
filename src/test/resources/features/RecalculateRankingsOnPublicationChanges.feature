@US-ADM-30
Feature: Recalculate rankings after publication changes
  In order that active subject and global totals only include currently eligible tests
  As an administrator
  I want rankings to be recalculated automatically when an official test is withdrawn or republished

  Background:
    Given the following published tests for a subject leaderboard
      | test   | type     | question scores |
      | Exam A | OFFICIAL | 2, 3            |
      | Exam B | OFFICIAL | 4               |

  Scenario: An attempt submitted while its test was withdrawn counts once the test is republished
    Given "student" submits "Exam B" with correct answers to questions "1" as "exam B result"
    And "student" answers questions "1" of "Exam A" without submitting as "pending result"
    When the administrator changes participation test "Exam A" to "WITHDRAWN"
    And "student" submits the pending attempt "pending result"
    Then the participation attempt "pending result" is submitted with score 2
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 4     |
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 4     |
    When the administrator changes participation test "Exam A" to "PUBLISHED"
    Then the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 6     |
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 6     |

  Scenario: Recalculation changes leaderboard totals but never the stored attempt scores
    Given "student" submits "Exam A" with correct answers to questions "1, 2" as "student result"
    And "student" submits "Exam B" with correct answers to questions "1" as "student exam B"
    And "rival" submits "Exam A" with correct answers to questions "1" as "rival result"
    When the administrator changes participation test "Exam A" to "WITHDRAWN"
    Then the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 4     |
    And the participation attempt "student result" is submitted with score 5
    And the participation attempt "rival result" is submitted with score 2
    When the administrator changes participation test "Exam A" to "PUBLISHED"
    Then the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 9     |
      | rival   | 2    | 2     |
    And the participation attempt "student result" is submitted with score 5
    And the participation attempt "rival result" is submitted with score 2
