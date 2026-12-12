@US-ADM-10
Feature: Edit an official test
  As an administrator
  I want to update an official test while preserving the version taken by students

  Background:
    Given the following published tests for the global leaderboard
      | test          | subject | type     | question scores |
      | Official exam | Maths   | OFFICIAL | 5               |
    And there is a second administrator named "official-editor"

  Scenario: An administrator who did not author the test can edit it directly
    Given I login as "official-editor" with password "password"
    And I remember the current version and audit target of official test "Official exam"
    When I change the description of official test "Official exam" to "Updated instructions"
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "official-editor" for that target
    And the official test has description "Updated instructions" on the same version without an attempt warning

  Scenario: An attempt in progress does not trigger a new version
    Given "student" has an in-progress attempt on official test "Official exam"
    And I login as "official-editor" with password "password"
    And I remember the current version and audit target of official test "Official exam"
    When I change the description of official test "Official exam" to "Clarified instructions"
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "official-editor" for that target
    And the official test has description "Clarified instructions" on the same version without an attempt warning

  Scenario: An edit creates a new version when students have submitted attempts
    Given "student" submits "Official exam" with correct answers to questions "1" as "original"
    And official attempt "original" predates version identifiers and review text snapshots
    And "student" submits "Official exam" with correct answers to questions "1" as "practice retake"
    And "rival" has an in-progress attempt on official test "Official exam"
    And I login as "official-editor" with password "password"
    And I remember the current version and audit target of official test "Official exam"
    When I change the first question of official test "Official exam" to "Updated question" worth 7 points
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "official-editor" for that target
    And the official attempt "original" shows question "Question 1", correct answer "Correct" and score 5
    And the official attempt "practice retake" shows question "Question 1", correct answer "Correct" and score 5
    And the official attempt "original" review identifies the version from before the edit
    And the official attempt "practice retake" review identifies the version from before the edit
    When "custom-only" submits "Official exam" with correct answers to questions "1" as "new version"
    Then the official attempt "new version" shows question "Updated question", correct answer "Correct" and score 7
    And the edit saved a new official test version with a submitted attempt count of 2 in the warning
    And the official attempt "new version" review identifies the version returned by the edit

  Scenario: An edit to the answer key offers correction and preserves the submitted result
    Given "student" submits "Official exam" with correct answers to questions "1" as "original"
    And I login as "official-editor" with password "password"
    And I remember the current version and audit target of official test "Official exam"
    When I mark option 2 of the first question of official test "Official exam" as correct
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "official-editor" for that target
    And the official attempt "original" shows question "Question 1", correct answer "Correct" and score 5
    When "rival" submits official test "Official exam" selecting option 2 of the first question as "new key"
    Then the official attempt "new key" shows question "Question 1", correct answer "Incorrect" and score 5
    And the official edit response offers the leaderboard correction flow
    And the edit saved a new official test version with a submitted attempt count of 1 in the warning

  Scenario: Retrying a metadata save keeps the version and audit entry from the first save
    Given "student" submits "Official exam" with correct answers to questions "1" as "original"
    And I login as "official-editor" with password "password"
    And I remember the current version and audit target of official test "Official exam"
    When I change the description of official test "Official exam" to "Updated instructions"
    Then The response code is 200
    And the edit saved a new official test version with a submitted attempt count of 1 in the warning
    Given I remember the current version and audit target of official test "Official exam"
    When I change the description of official test "Official exam" to "Updated instructions"
    Then The response code is 200
    And the official test has description "Updated instructions" on the same version without an attempt warning
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "official-editor" for that target

  Scenario: A student cannot edit an official test
    Given I login as "demo" with password "password"
    When I change the description of official test "Official exam" to "Unauthorized instructions"
    Then The response code is 403
