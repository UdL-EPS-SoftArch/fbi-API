@US-ADM-17
Feature: Correct a leaderboard affected by an error

  Background:
    Given I remember the current leaderboard period
    And the following published tests for the global leaderboard
      | test          | subject | type     | question scores |
      | Official exam | Maths   | OFFICIAL | 5, 3            |
      | History exam  | History | OFFICIAL | 2               |
    And "student" submits "Official exam" with correct answers to questions "1" as "first result"
    And "rival" submits "Official exam" with correct answers to questions "2" as "second result"
    And I read the current rankings for period closure
    And the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 5     |
      | Global      | rival   | 2    | 3     |
      | Maths       | student | 1    | 5     |
      | Maths       | rival   | 2    | 3     |
    And I remember those rankings for period closure
    And I login as "admin" with password "password"
    And the correction attempt "first result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered
    And the correction has no audit entry or notifications

  @US-ADM-35
  Scenario: Preview and apply a corrected answer key
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then the correction preview shows
      | student | scoreBefore | scoreAfter | globalRankBefore | globalRankAfter | subjectRankBefore | subjectRankAfter |
      | student | 5           | 0          | 1                | 2               | 1                 | 2                |
      | rival   | 3           | 3          | 2                | 1               | 2                 | 1                |
    And the correction attempt "first result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered
    And the correction has no audit entry or notifications
    When I read the current rankings for period closure
    Then the rankings match those saved before closure
    When I apply the previewed correction with reason "Incorrect answer key"
    Then The response code is 201
    And the correction attempt "first result" has score 0 and counters 0 correct, 1 incorrect, 4 unanswered
    And the correction attempt "second result" has score 3 and counters 1 correct, 0 incorrect, 4 unanswered
    And the correction audit records "admin" and reason "Incorrect answer key"
    And only students "student" and "rival" receive one correction notification each
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | rival   | 1    | 3     |
      | Global      | student | 2    | 0     |
      | Maths       | rival   | 1    | 3     |
      | Maths       | student | 2    | 0     |
    When "custom-only" submits the official exam with option 2 of question 1 as "new key result"
    Then the correction attempt "new key result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered

  Scenario: Annul a question without assigning points or counting an answer
    When I request an annulment of question 1
    Then the correction preview shows
      | student | scoreBefore | scoreAfter | globalRankBefore | globalRankAfter | subjectRankBefore | subjectRankAfter |
      | student | 5           | 0          | 1                | 2               | 1                 | 2                |
      | rival   | 3           | 3          | 2                | 1               | 2                 | 1                |
    When I apply the previewed correction with reason "Ambiguous question"
    Then The response code is 201
    And the correction attempt "first result" has score 0 and counters 0 correct, 0 incorrect, 4 unanswered
    And the correction attempt "second result" has score 3 and counters 1 correct, 0 incorrect, 3 unanswered
    And only students "student" and "rival" receive one correction notification each
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | rival   | 1    | 3     |
      | Global      | student | 2    | 0     |
      | Maths       | rival   | 1    | 3     |
      | Maths       | student | 2    | 0     |
    When "custom-only" submits "Official exam" with correct answers to questions "2" as "annulled question result"
    Then the correction attempt "annulled question result" has score 3 and counters 1 correct, 0 incorrect, 3 unanswered

  Scenario Outline: Only administrators can start, apply or cancel corrections
    Given <actor>
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is <status>
    Given I login as "admin" with password "password"
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 201
    Given <actor>
    When I apply the previewed correction with reason "Incorrect answer key"
    Then The response code is <status>
    When I cancel the previewed correction
    Then The response code is <status>
    And the correction has no audit entry or notifications

    Examples:
      | actor                                      | status |
      | I'm not logged in                          | 401    |
      | I login as "demo" with password "password" | 403    |

  Scenario: The replacement option must belong to the question being corrected
    When I request a REGRADE correction with option 2 of question 2 and confirmation ""
    Then The response code is 400
    And the correction has no audit entry or notifications

  Scenario: Applying a correction requires a reason
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 201
    When I apply the previewed correction with reason "  "
    Then The response code is 400
    And the correction attempt "first result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered
    And the correction has no audit entry or notifications

  Scenario: Applying a correction twice records only one success
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 201
    When I apply the previewed correction with reason "Incorrect answer key"
    Then The response code is 201
    When I apply the previewed correction with reason "Duplicate request"
    Then The response code is 409
    And the correction audit records "admin" and reason "Incorrect answer key"
    And only students "student" and "rival" receive one correction notification each

  Scenario: A new submission invalidates the preview
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 201
    When "custom-only" submits "Official exam" with correct answers to questions "1, 2" as "new result"
    And I login as "admin" with password "password"
    And I apply the previewed correction with reason "Incorrect answer key"
    Then The response code is 409
    And the correction attempt "first result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered
    And the correction attempt "new result" has score 8 and counters 2 correct, 0 incorrect, 3 unanswered
    And the correction has no audit entry or notifications

  Scenario: A closed period must be explicitly reopened for each correction
    Given "custom-only" submits "History exam" with correct answers to questions "1" as "archived history result"
    And I login as "admin" with password "password"
    When I close the remembered leaderboard period with confirmation "CLOSE"
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends
    When the administrator changes participation test "History exam" to "WITHDRAWN"
    Then The response code is 200
    When "student" submits "Official exam" with correct answers to questions "1" as "current result"
    And I login as "admin" with password "password"
    And I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 409
    When I request a REGRADE correction with option 2 of question 1 and confirmation "reopen"
    Then The response code is 400
    When I request a REGRADE correction with option 2 of question 1 and confirmation "REOPEN"
    Then The response code is 201
    When I apply the previewed correction with reason "Historical answer key error"
    Then The response code is 201
    And the new leaderboard period is still active
    And the correction attempt "first result" has score 0 and counters 0 correct, 1 incorrect, 4 unanswered
    And the correction attempt "current result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered
    When I read the closed rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | rival   | 1    | 3     |
      | Global      | custom-only | 2 | 2   |
      | Global      | student | 3    | 0     |
      | Maths       | rival   | 1    | 3     |
      | Maths       | student | 2    | 0     |
      | History     | custom-only | 1 | 2   |
    When I read the current rankings for period closure
    Then the rankings for period closure contain
      | leaderboard | student | rank | score |
      | Global      | student | 1    | 5     |
      | Maths       | student | 1    | 5     |
    When I request an annulment of question 1
    Then The response code is 409
    When "custom-only" submits the official exam with option 2 of question 1 as "future result"
    Then the correction attempt "future result" has score 5 and counters 1 correct, 0 incorrect, 4 unanswered

  @US-ADM-18
  Scenario: A correction in progress blocks closing a period until cancelled
    When I request a REGRADE correction with option 2 of question 1 and confirmation ""
    Then The response code is 201
    When I close the remembered leaderboard period with confirmation "CLOSE"
    Then The response code is 409
    And the remembered leaderboard period is still active
    When I cancel the previewed correction
    Then The response code is 201
    When I apply the previewed correction with reason "Cancelled correction"
    Then The response code is 409
    And the correction has no audit entry or notifications
    When I close the remembered leaderboard period with confirmation "CLOSE"
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends
