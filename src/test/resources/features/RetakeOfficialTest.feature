@US-EST-49
Feature: Retake a completed official test for practice
  Background:
    Given the following published tests for the global leaderboard
      | test          | subject | type     | question scores |
      | Official exam | Maths   | OFFICIAL | 5, 3            |
      | History exam  | History | OFFICIAL | 2               |
    And "student" submits "Official exam" with correct answers to questions "1" as "first result"

  Scenario: A completed official test can be reopened and started as practice
    When the student opens the official exam
    Then The response code is 200
    And the official exam progress shows 1 attempt with a best score of 5 and a leaderboard score of 5
    When the student starts a retake of the official exam
    Then the new attempt is in progress and marked as practice without leaderboard credit

  Scenario: A higher retake score improves the personal best and is recorded as practice
    Given "rival" submits "Official exam" with correct answers to questions "2" as "rival result"
    And I read the current rankings for period closure
    And I remember those rankings for period closure
    When "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    Then the correction attempt "practice result" has score 8 and counters 5 correct, 0 incorrect, 0 unanswered
    And the official exam progress shows 2 attempts with a best score of 8 and a leaderboard score of 5
    When I read the current rankings for period closure
    Then the rankings match those saved before closure
    And the official exam submissions appear in history under their respective types

  Scenario: A perfect retake does not change competitive badge progress or award either badge
    Given these badge requirements exist
      | name                     | requirementType      | requirementValue | active |
      | Retake score milestone   | OFFICIAL_SCORE_TOTAL | 8                | true   |
      | Retake perfect milestone | PERFECT_SCORES       | 1                | true   |
    When I request my badge progress
    Then the pending badges include these requirements and progress values
      | name                     | requirementType      | requirementValue | progress |
      | Retake score milestone   | OFFICIAL_SCORE_TOTAL | 8                | 5        |
      | Retake perfect milestone | PERFECT_SCORES       | 1                | 0        |
    When "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    And I request my badge progress
    Then the pending badges include these requirements and progress values
      | name                     | requirementType      | requirementValue | progress |
      | Retake score milestone   | OFFICIAL_SCORE_TOTAL | 8                | 5        |
      | Retake perfect milestone | PERFECT_SCORES       | 1                | 0        |

  Scenario: A competitive regrade previews only the first submission
    Given I remember the current leaderboard period
    And "rival" submits "Official exam" with correct answers to questions "2" as "rival result"
    And "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    And I login as "admin" with password "password"
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then the correction preview shows
      | student | scoreBefore | scoreAfter | globalRankBefore | globalRankAfter | subjectRankBefore | subjectRankAfter |
      | student | 5           | 0          | 1                | 2               | 1                 | 2                |
      | rival   | 3           | 3          | 2                | 1               | 2                 | 1                |
    And the competitive correction changes only the attempt "first result"
    When I apply the previewed correction with reason "Incorrect answer key"
    Then The response code is 201
    And the correction attempt "first result" has score 0 and counters 0 correct, 1 incorrect, 4 unanswered
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | rival   | 1    | 3     |
      | Global      | student | 2    | 0     |
      | Maths       | rival   | 1    | 3     |
      | Maths       | student | 2    | 0     |

  Scenario: A retake remains practice after the competitive period changes
    Given I remember the current leaderboard period
    And I read the current rankings for period closure
    And the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 5     |
      | Maths       | student | 1    | 5     |
    And I remember those rankings for period closure
    And I login as "admin" with password "password"
    When I confirm closure of the remembered leaderboard period
    Then The response code is 201
    When "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    And I read the closed rankings for period closure
    Then the rankings match those saved before closure
    When I read the current rankings for period closure
    Then all rankings for period closure are empty
    And the official exam submissions appear in history under their respective types

  Scenario: Existing retakes are classified when the application starts
    Given "student" submits "Official exam" with correct answers to questions "1, 2, 3, 4, 5" as "practice result"
    And the official exam submissions were stored before practice classification
    When the application classifies existing official retakes
    Then the official exam submissions appear in history under their respective types
    And the official exam progress shows 2 attempts with a best score of 8 and a leaderboard score of 5
