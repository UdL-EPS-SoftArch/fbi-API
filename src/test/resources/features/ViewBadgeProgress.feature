@US-EST-28
Feature: View badge requirements and progress
  As a student
  I want to see badge requirements and my progress
  So that I know which objectives I still need to complete

  Scenario: Progress uses only my completed regular attempts on official tests
    Given the badge progress students exist
    And these badge requirements exist
      | name            | requirementType          | requirementValue | active |
      | Official exams  | OFFICIAL_TESTS_COMPLETED | 5                | true   |
      | Perfect exams   | PERFECT_SCORES           | 4                | true   |
      | Official points | OFFICIAL_SCORE_TOTAL     | 30               | true   |
    And these attempts are recorded for badge progress
      | student | test      | testType | attemptType | status      | score | correct | incorrect | unanswered |
      | first   | Exam A    | OFFICIAL | REGULAR     | SUBMITTED   | 8     | 4       | 0         | 0          |
      | first   | Exam A    | OFFICIAL | REGULAR     | SUBMITTED   | 5     | 3       | 1         | 0          |
      | first   | Exam B    | OFFICIAL | REGULAR     | SUBMITTED   | 6     | 3       | 0         | 1          |
      | first   | Exam C    | OFFICIAL | REGULAR     | SUBMITTED   | 4     | 2       | 2         | 0          |
      | first   | Exam D    | OFFICIAL | REGULAR     | IN_PROGRESS |       |         |           |            |
      | first   | Exam E    | OFFICIAL | VALIDATION  | SUBMITTED   | 10    | 4       | 0         | 0          |
      | first   | Practice  | CUSTOM   | REGULAR     | SUBMITTED   | 10    | 4       | 0         | 0          |
      | second  | Exam F    | OFFICIAL | REGULAR     | SUBMITTED   | 10    | 4       | 0         | 0          |
    When the "first" badge progress student opens their badge progress
    Then The response code is 200
    And the pending badges include these requirements and progress values
      | name            | requirementType          | requirementValue | progress |
      | Official exams  | OFFICIAL_TESTS_COMPLETED | 5                | 3        |
      | Perfect exams   | PERFECT_SCORES           | 4                | 1        |
      | Official points | OFFICIAL_SCORE_TOTAL     | 30               | 18       |

  Scenario: An inactive earned badge remains visible to its holder
    Given the badge progress students exist
    And these badge requirements exist
      | name            | requirementType          | requirementValue | active |
      | Official exams  | OFFICIAL_TESTS_COMPLETED | 5                | true   |
      | Retired badge   | OFFICIAL_TESTS_COMPLETED | 1                | false  |
    And the "first" badge progress student earned "Official exams" and hid it on their public profile
    And the "first" badge progress student earned "Retired badge" and hid it on their public profile
    When the "first" badge progress student opens their badge progress
    Then The response code is 200
    And the badge progress marks "Official exams" as earned
    And the badge progress marks "Retired badge" as earned
    When the "second" badge progress student opens their badge progress
    Then The response code is 200
    And the pending badges include these requirements and progress values
      | name            | requirementType          | requirementValue | progress |
      | Official exams  | OFFICIAL_TESTS_COMPLETED | 5                | 0        |
    And the badge progress does not list "Retired badge"

  Scenario: Badge progress requires authentication
    Given I'm not logged in
    When I request my badge progress
    Then The response code is 401
