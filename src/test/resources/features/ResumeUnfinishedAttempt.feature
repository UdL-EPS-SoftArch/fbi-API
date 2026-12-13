@us-est-45
Feature: Resume an unfinished attempt

  Scenario: Reopening a test restores the latest saved selection
    Given a published official attempt test
    And the student starts an official attempt
    And the student saves and changes an official answer
    When the student reopens the test
    Then the original attempt is still in progress with the latest saved selection

  Scenario Outline: Concurrent starts leave one open attempt per student and test
    Given a published <type> test for resuming attempts
    When the student sends two concurrent start requests for the test
    Then one start succeeds and the other conflicts
    And the successful start is the only open attempt
    When the student submits the open attempt
    Then the student can start a new attempt on the same test

    Examples:
      | type     |
      | official |
      | custom   |

  Scenario: An official attempt is graded and ranked only after submission
    Given a published official attempt test
    And the student starts an official attempt
    And the student saves and changes an official answer
    Then the open attempt and its saved answer have no grade
    And the official attempt has no active leaderboard contribution
    When the student answers the second official question and submits
    Then the official result has score 2 with one correct answer, one incorrect answer and 0 unanswered
    And the official attempt contributes 2 points to both leaderboards

  Scenario: An open attempt is submitted once at seven days with its latest saved selection
    Given a published official attempt test
    And the student starts an official attempt
    And the student saves and changes an official answer
    And the open attempt is one second short of seven days with a recently edited answer
    When the scheduled attempt expiry runs
    Then the open attempt and its saved answer have no grade
    And the official attempt has no active leaderboard contribution
    When one second elapses for the open attempt
    And the scheduled attempt expiry runs
    Then the expired attempt is graded using the last saved selection
    And the official attempt contributes 2 points to both leaderboards
    When the scheduled attempt expiry runs
    Then the automatic submission result and timestamp are unchanged
    And the official attempt contributes 2 points to both leaderboards
