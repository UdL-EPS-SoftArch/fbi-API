@US-ADM-31
Feature: Preserve past submissions when editing question scores
  In order that historical results remain stable
  As a test author
  I want edits to a test with submitted attempts to create a new version without rewriting past scores

  Background:
    Given the following published tests for the global leaderboard
      | test             | subject | type     | question scores |
      | Custom quiz      | Maths   | CUSTOM   | 5               |
      | Unattempted exam | Maths   | OFFICIAL | 5               |

  Scenario: Changing a question score of a custom test with submissions creates a new version
    Given "student" submits "Custom quiz" with correct answers to questions "1" as "original"
    And I login as the author of "Custom quiz" and remember its version
    When I change the first question of "Custom quiz" to "Updated question" worth 7 points
    Then The response code is 200
    And the edit saved a new version of "Custom quiz" with a submitted attempt count of 1 in the warning
    And the edit response does not offer the leaderboard correction flow
    And the attempt "original" shows question "Question 1", correct answer "Correct" and score 5
    And the attempt "original" review identifies the version from before the edit
    When "custom-only" submits "Custom quiz" with correct answers to questions "1" as "new version"
    Then the attempt "new version" shows question "Updated question", correct answer "Correct" and score 7
    And the attempt "new version" review identifies the version returned by the edit

  Scenario: Changing the answer key of a custom test with submissions keeps the past result
    Given "student" submits "Custom quiz" with correct answers to questions "1" as "original"
    And I login as the author of "Custom quiz" and remember its version
    When I mark option 2 of the first question of "Custom quiz" as correct
    Then The response code is 200
    And the edit saved a new version of "Custom quiz" with a submitted attempt count of 1 in the warning
    And the edit response does not offer the leaderboard correction flow
    And the attempt "original" shows question "Question 1", correct answer "Correct" and score 5

  Scenario Outline: Editing a test without submitted attempts keeps its version
    Given I login as the author of "<test>" and remember its version
    When I change the first question of "<test>" to "Reworded question" worth 7 points
    Then The response code is 200
    And "<test>" keeps its version and the edit gives no attempt warning
    Examples:
      | test             |
      | Custom quiz      |
      | Unattempted exam |
