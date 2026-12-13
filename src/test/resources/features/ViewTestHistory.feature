@us-est-24
Feature: View my test history
  As a student
  I want to see my completed tests
  So that I can track my academic progress

  Scenario: Completed attempts appear newest first with their results
    Given a student has a newer practice result recorded before an older official result
    And the student has two unfinished attempts
    And another student has submitted the official exam
    When the student opens their test history
    Then The response code is 200
    And the test history contains exactly these results in order
      | test            | subject      | submittedAt          | practice | score | correct | mistakes | withdrawn | counts |
      | Practice quiz   | Databases    | 2025-03-03T10:00:00Z | true     | 7     | 3       | 2        | false     | false  |
      | Official exam   | Architecture | 2025-03-01T10:00:00Z | false    | 2     | 1       | 1        | false     | true   |
    When the student opens page 0 of their test history with 1 result per page
    Then The response code is 200
    And the first test history page contains only "Practice quiz" out of 2 results

  Scenario: The owner can open the detailed results from the history
    Given a student has a submitted official exam in their test history
    When the student requests their test history by user URI
    Then The response code is 200
    When the student follows the first test history result link
    Then The response code is 200
    And the results summary has 2 of 9 points with one correct, one incorrect and 1 unanswered

  Scenario Outline: Another user cannot access the student's history
    Given a student has a submitted official exam in their test history
    And I login as "<viewer>" with password "password"
    When I request the student's test history by user URI
    Then The response code is 403

    Examples:
      | viewer |
      | demo   |
      | admin  |

  Scenario: An administrator's own history excludes the student's attempt
    Given a student has a submitted official exam in their test history
    And I login as "admin" with password "password"
    When I request my test history
    Then The response code is 200
    And my test history has no results

  Scenario: History requires authentication
    Given a student has a submitted official exam in their test history
    And I'm not logged in
    When I request the student's test history by user URI
    Then The response code is 401

  Scenario: A completed exam stays in history after withdrawal and no longer counts
    Given a student has a submitted official exam in their test history
    And the administrator withdraws the official exam after submission
    When the student opens their test history
    Then The response code is 200
    And the test history contains exactly these results in order
      | test          | subject      | submittedAt          | practice | score | correct | mistakes | withdrawn | counts |
      | Official exam | Architecture | 2025-03-01T10:00:00Z | false    | 2     | 1       | 1        | true      | false  |
    When the student follows the first test history result link
    Then The response code is 200
    And the results summary has 2 of 9 points with one correct, one incorrect and 1 unanswered
