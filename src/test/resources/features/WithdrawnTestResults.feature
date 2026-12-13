@US-EST-37
Feature: Review results after a test is withdrawn
  In order not to lose evidence of my work
  As an authenticated user
  I want my submitted attempts to stay visible after a test is withdrawn

  # The history list of a withdrawn test is covered by ViewTestHistory.feature, and the return of
  # the leaderboard contribution by TakeOfficialTest.feature
  Scenario: A withdrawn test keeps its results, labelled as not counting until republication
    Given a student has a submitted official exam in their test history
    And the administrator withdraws the official exam after submission
    Then the attempt and its review are marked as withdrawn: true
    And the student cannot open or retake the official exam
    Given the official exam is published again
    Then the attempt and its review are marked as withdrawn: false
