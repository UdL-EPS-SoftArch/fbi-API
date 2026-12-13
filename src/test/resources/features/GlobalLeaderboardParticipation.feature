@US-EST-06
Feature: Official results contribute to the global leaderboard
  Background:
    Given the following published tests for the global leaderboard
      | test     | subject | type     | question scores |
      | Exam A   | Maths   | OFFICIAL | 2, 3            |
      | Exam B   | History | OFFICIAL | 4               |
      | Practice | Maths   | CUSTOM   | 7               |

  Scenario: Subject scores add up and update the global position
    Given "rival" submits "Exam A" with correct answers to questions "2" as "rival result"
    When "student" submits "Exam A" with correct answers to questions "1" as "maths result"
    Then the current global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    When "student" submits "Exam B" with correct answers to questions "1" as "history result"
    Then the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 6     |
      | rival   | 2    | 3     |
    When "student" submits "Exam A" with correct answers to questions "1, 2" as "retake result"
    Then the participation attempt "retake result" is submitted with score 5
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 6     |
      | rival   | 2    | 3     |

  Scenario: Withdrawal removes the global contribution and republication restores it
    Given "rival" submits "Exam A" with correct answers to questions "2" as "rival result"
    And "student" submits "Exam A" with correct answers to questions "1" as "maths result"
    And "student" submits "Exam B" with correct answers to questions "1" as "history result"
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 6     |
      | rival   | 2    | 3     |
    When the administrator changes participation test "Exam B" to "WITHDRAWN"
    Then The response code is 200
    And the current global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    When the administrator changes participation test "Exam B" to "PUBLISHED"
    Then The response code is 200
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 6     |
      | rival   | 2    | 3     |

  Scenario: Custom and administrator results leave the global ranking unchanged
    Given "student" submits "Exam A" with correct answers to questions "1" as "maths result"
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 2     |
    When "student" submits "Practice" with correct answers to questions "1" as "practice result"
    And "custom-only" submits "Practice" with correct answers to questions "1" as "custom-only result"
    And "admin" submits "Exam A" with correct answers to questions "1, 2" as "admin result"
    Then the participation attempt "practice result" is submitted with score 7
    And the participation attempt "custom-only result" is submitted with score 7
    And the participation attempt "admin result" is submitted with score 5
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 2     |
    When "rival" submits "Exam A" with correct answers to questions "2" as "rival result"
    Then the current global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |

  Scenario: A new period starts empty and keeps the closed period viewable
    Given "rival" submits "Exam A" with correct answers to questions "2" as "old rival result"
    And "student" submits "Exam A" with correct answers to questions "1" as "old student result"
    And the current global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    When a new leaderboard period has started after those results
    Then the current global ranking for participation contains
      | student | rank | score |
    When "student" submits "Exam B" with correct answers to questions "1" as "new student result"
    Then the closed global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 4     |
    When "student" submits "Exam A" with correct answers to questions "2" as "maths retake"
    Then the participation attempt "maths retake" is submitted with score 3
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 4     |
    And the closed global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
