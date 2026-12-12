@US-ADM-18
Feature: Close leaderboard periods

  Background:
    Given I remember the current leaderboard period

  Scenario: Closing a period preserves every ranking and starts an empty period
    Given the following published tests for the global leaderboard
      | test    | subject | type     | question scores |
      | Exam A  | Maths   | OFFICIAL | 2, 3            |
      | Exam B  | History | OFFICIAL | 4, 6            |
    And "rival" submits "Exam A" with correct answers to questions "2" as "old rival result"
    And "student" submits "Exam A" with correct answers to questions "1" as "old maths result"
    And "student" submits "Exam B" with correct answers to questions "1" as "old history result"
    And I'm not logged in
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 6     |
      | Global      | rival   | 2    | 3     |
      | Maths       | rival   | 1    | 3     |
      | Maths       | student | 2    | 2     |
      | History     | student | 1    | 4     |
    And I remember those rankings for period closure
    Given I login as "admin" with password "password"
    When I confirm closure of the remembered leaderboard period
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends
    When I read the audit log
    Then the remembered period closure is recorded by "admin"
    Given I'm not logged in
    When I list the leaderboard periods for closure
    Then the closed and new active periods are available in the period list
    When I read the closed rankings for period closure
    Then the rankings match those saved before closure
    When I read the current rankings for period closure
    Then all rankings for period closure are empty
    When I read the new rankings for period closure
    Then all rankings for period closure are empty

  Scenario: New official results and publication changes only affect the active rankings
    Given the following published tests for the global leaderboard
      | test    | subject | type     | question scores |
      | Exam A  | Maths   | OFFICIAL | 2, 3            |
      | Exam B  | History | OFFICIAL | 4, 6            |
      | Exam C  | History | OFFICIAL | 6               |
    And "rival" submits "Exam A" with correct answers to questions "2" as "old rival result"
    And "student" submits "Exam B" with correct answers to questions "1" as "old history result"
    And I'm not logged in
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 4     |
      | Global      | rival   | 2    | 3     |
      | Maths       | rival   | 1    | 3     |
      | History     | student | 1    | 4     |
    And I remember those rankings for period closure
    Given I login as "admin" with password "password"
    When I confirm closure of the remembered leaderboard period
    Then The response code is 201
    When "student" submits "Exam C" with correct answers to questions "1" as "new history result"
    And I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 6     |
      | History     | student | 1    | 6     |
    When I read the closed rankings for period closure
    Then the rankings match those saved before closure
    When the administrator changes participation test "Exam C" to "WITHDRAWN"
    Then The response code is 200
    When I read the current rankings for period closure
    Then all rankings for period closure are empty
    When I read the closed rankings for period closure
    Then the rankings match those saved before closure
    When the administrator changes participation test "Exam C" to "PUBLISHED"
    Then The response code is 200
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 6     |
      | History     | student | 1    | 6     |
    When I read the closed rankings for period closure
    Then the rankings match those saved before closure

  Scenario: The subject leaderboard period filter selects historical scores
    Given the following published tests for the global leaderboard
      | test   | subject | type     | question scores |
      | Exam A | Maths   | OFFICIAL | 2               |
    And "student" submits "Exam A" with correct answers to questions "1" as "current result"
    And an older period has a "Maths" ranking with score 17 for "student"
    And I'm not logged in
    When I select that older period in the "Maths" leaderboard
    Then the selected subject leaderboard contains only "student" in position 1 with score 17

  Scenario Outline: Only an administrator who supplies the exact phrase can close a period
    Given <actor>
    When I close that leaderboard period with flag "true" and typed text "<confirmation>"
    Then The response code is <status>
    And the remembered leaderboard period is still active

    Examples:
      | actor                                       | confirmation    | status |
      | I'm not logged in                           | Periodo inicial | 401    |
      | I login as "demo" with password "password"   | Periodo inicial | 403    |
      | I login as "admin" with password "password"  |                 | 400    |
      | I login as "admin" with password "password"  | periodo inicial | 400    |

  Scenario: Repeating a closure cannot close the next period
    Given I login as "admin" with password "password"
    When I confirm closure of the remembered leaderboard period
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends
    When I confirm closure of the remembered leaderboard period
    Then The response code is 409
    And the new leaderboard period is still active
    When I read the audit log
    Then the remembered period closure is recorded by "admin"

  Scenario: Concurrent confirmations can close the same period only once
    Given The account "demo" is an administrator
    When "admin" and "demo" concurrently confirm closure of the remembered period
    Then one closure succeeds and the other is rejected as already closed
    And exactly one new active leaderboard period starts when the remembered period ends
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the remembered period closure has a single successful audit entry

  Scenario: Editing a leaderboard entry cannot rewrite a closed period
    Given the following published tests for the global leaderboard
      | test   | subject | type     | question scores |
      | Exam A | Maths   | OFFICIAL | 2               |
    And an older period has a "Maths" ranking with score 17 for "student"
    And I login as "admin" with password "password"
    When I try to change the score of the archived leaderboard entry
    Then The response code is 409
    When I select that older period in the "Maths" leaderboard
    Then the selected subject leaderboard contains only "student" in position 1 with score 17
