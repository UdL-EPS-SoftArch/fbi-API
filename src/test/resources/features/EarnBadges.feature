@US-EST-26
Feature: Earn badges automatically
  As a student
  I want to earn badges when I meet their requirements
  So that my achievements are recognized

  Background:
    Given the following published tests for the global leaderboard
      | test          | subject | type     | question scores |
      | Official exam | Maths   | OFFICIAL | 3               |
      | Second exam   | Maths   | OFFICIAL | 5               |
      | Practice      | Maths   | CUSTOM   | 10              |

  Scenario Outline: A graded official attempt awards a badge and notifies the student
    Given an active award badge with requirement "<type>" and threshold <threshold>
    When "student" submits "Practice" with correct answers to questions "1, 2, 3, 4, 5" as "practice"
    And "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "first"
    And "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "repeat"
    Then "student" has 0 awards for the badge
    And "student" has 0 notifications for the badge
    When "student" submits "Second exam" with correct answers to questions "1, 2, 3, 4, 5" as "qualifying"
    Then "student" has 1 award for the badge
    And "student" has 1 notification for the badge
    And "rival" has 0 notifications for the badge

    Examples:
      | type                     | threshold |
      | OFFICIAL_TESTS_COMPLETED | 2         |
      | PERFECT_SCORES           | 2         |
      | OFFICIAL_SCORE_TOTAL     | 8         |

  Scenario: Further official submissions do not duplicate an award or its notification
    Given an active award badge with requirement "OFFICIAL_TESTS_COMPLETED" and threshold 1
    When "student" submits "Official exam" with correct answers to questions "1" as "qualifying"
    Then "student" has 1 award for the badge
    When "student" submits "Second exam" with correct answers to questions "1" as "later"
    Then "student" has 1 award for the badge
    And "student" has 1 notification for the badge

  Scenario Outline: Clients cannot create an award directly
    Given an active award badge with requirement "OFFICIAL_TESTS_COMPLETED" and threshold 1
    When "<actor>" requests a direct badge award for "student"
    Then The response code is <status>
    And "student" has 0 awards for the badge

    Examples:
      | actor     | status |
      | student   | 403    |
      | admin     | 403    |
      | anonymous | 401    |

  Scenario: An existing award cannot be transferred to another student
    Given an active award badge with requirement "OFFICIAL_TESTS_COMPLETED" and threshold 1
    And "rival" already owns the award badge
    When "rival" tries to transfer the award badge to "student"
    Then The response code is 403
    And "rival" has 1 award for the badge
    And "student" has 0 awards for the badge

  Scenario: Administrators do not earn badges even when they meet the threshold
    Given an active award badge with requirement "OFFICIAL_TESTS_COMPLETED" and threshold 0
    When "admin" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "validation"
    Then "admin" has 0 awards for the badge

  Scenario Outline: The next evaluation counts achievements from before a badge was available
    Given "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "past result"
    When the administrator <change> a badge for one perfect official test
    Then "student" has 0 awards for the badge
    When "student" submits "Second exam" with correct answers to questions "1" as "later imperfect result"
    Then "student" has 1 award for the badge

    Examples:
      | change      |
      | adds        |
      | reactivates |

  Scenario: A deactivated badge is unavailable at the next evaluation
    Given an active award badge with requirement "OFFICIAL_TESTS_COMPLETED" and threshold 1
    And the administrator deactivates the award badge
    When "student" submits "Official exam" with correct answers to questions "1" as "qualifying"
    Then "student" has 0 awards for the badge
    And "student" has 0 notifications for the badge

  Scenario: A custom submission does not trigger an evaluation even when official history qualifies
    Given "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "past result"
    And the administrator adds a badge for one perfect official test
    When "student" submits "Practice" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    Then "student" has 0 awards for the badge

  Scenario: A leaderboard update can award a badge without a new official submission
    Given "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "past result"
    And "rival" submits "Second exam" with correct answers to questions "1" as "ranked result"
    And the administrator adds a badge for one perfect official test
    Then "student" has 0 awards for the badge
    And the current global ranking for participation contains
      | student | rank | score |
      | rival   | 1    | 5     |
      | student | 2    | 3     |
    When the administrator changes participation test "Second exam" to "WITHDRAWN"
    Then The response code is 200
    And the current global ranking for participation contains
      | student | rank | score |
      | student | 1    | 3     |
    And "student" has 1 award for the badge
    And "student" has 1 notification for the badge
