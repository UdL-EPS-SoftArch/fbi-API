@US-EST-05
Feature: Official test results count toward the subject leaderboard
  Background:
    Given the following published tests for a subject leaderboard
      | test       | type     | question scores |
      | Exam A     | OFFICIAL | 2, 3            |
      | Exam B     | OFFICIAL | 4               |
      | Practice   | CUSTOM   | 7               |

  Scenario: The first completed attempt of each official test adds to the subject score
    Given "rival" submits "Exam A" with correct answers to questions "2" as "rival result"
    When "student" abandons an attempt on "Exam A"
    Then the participation leaderboard contains
      | student | rank | score |
      | rival   | 1    | 3     |
    When "student" submits "Exam A" with correct answers to questions "1" as "first result"
    Then the participation attempt "first result" is submitted with score 2
    And the participation leaderboard contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    When "student" submits "Exam B" with correct answers to questions "1" as "second result"
    Then the participation attempt "second result" is submitted with score 4
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 6     |
      | rival   | 2    | 3     |

  Scenario: A higher score on a retake leaves the subject leaderboard unchanged
    Given "rival" submits "Exam A" with correct answers to questions "2" as "rival result"
    And "student" submits "Exam A" with correct answers to questions "1" as "first result"
    And the participation leaderboard contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |
    When "student" submits "Exam A" with correct answers to questions "1, 2" as "retake result"
    Then the participation attempt "retake result" is submitted with score 5
    And the participation leaderboard contains
      | student | rank | score |
      | rival   | 1    | 3     |
      | student | 2    | 2     |

  Scenario: A custom test result leaves the subject leaderboard unchanged
    Given "student" submits "Exam A" with correct answers to questions "1" as "first result"
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 2     |
    When "student" submits "Practice" with correct answers to questions "1" as "custom result"
    Then the participation attempt "custom result" is submitted with score 7
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 2     |

  Scenario: Withdrawal removes the contribution and republication restores it
    Given "student" submits "Exam A" with correct answers to questions "1" as "first result"
    And "student" submits "Exam B" with correct answers to questions "1" as "second result"
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 6     |
    When the administrator changes participation test "Exam A" to "WITHDRAWN"
    Then The response code is 200
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 4     |
    And the participation attempt "first result" is submitted with score 2
    When the administrator changes participation test "Exam A" to "PUBLISHED"
    Then The response code is 200
    And the participation leaderboard contains
      | student | rank | score |
      | student | 1    | 6     |
