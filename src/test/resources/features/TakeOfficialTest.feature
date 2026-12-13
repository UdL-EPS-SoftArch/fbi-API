@us-est-01
Feature: Take an official test
  Scenario: Starting exposes questions and options without grading data
    Given a published official attempt test
    When the student starts an official attempt
    Then the official attempt exposes its questions without answer keys

  Scenario: Answer selections are saved and can be changed
    Given a published official attempt test
    And the student starts an official attempt
    When the student saves and changes an official answer
    Then the changed official answer is saved once

  Scenario: Submitting grades the saved selections
    Given a published official attempt test
    And the student starts an official attempt
    And the student saves and changes an official answer
    When the student answers the second official question and submits
    Then the official result has score 2 with one correct answer, one incorrect answer and 0 unanswered

  Scenario: A withdrawn test counts after republication
    Given a published official attempt test with five questions
    And the student starts an official attempt
    And the student saves and changes an official answer
    And the student answers the second official question
    When the official test is withdrawn and the student submits
    Then the official result has score 2 with one correct answer, one incorrect answer and 3 unanswered
    And the official attempt has no active leaderboard contribution
    When the official test is republished
    Then the official attempt contributes 2 points to both leaderboards
