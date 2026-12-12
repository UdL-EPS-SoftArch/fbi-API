@US-EST-36
Feature: View my subject and global score breakdown
  In order to verify my ranking and identify where to improve
  As a student
  I want to see which eligible official tests make up each subject total and my global total

  Background:
    Given There is a registered user with username "ana" and password "password" and email "ana@sample.app"
    And There is a registered user with username "bea" and password "password" and email "bea@sample.app"
    And these published official tests exist for the breakdown
      | subject     | test            |
      | Mathematics | Algebra 2024    |
      | Mathematics | Calculus 2023   |
      | Physics     | Kinematics 2024 |
    And "ana" submitted these official attempts in order
      | test            | score |
      | Algebra 2024    | 80    |
      | Calculus 2023   | 70    |
      | Kinematics 2024 | 80    |

  Scenario: Each subject lists its contributing tests and the totals add up
    Given I login as "ana" with password "password"
    When I request the score breakdown of "ana"
    Then The response code is 200
    And the breakdown of subject "Mathematics" contains
      | test          | countedScore | counting |
      | Algebra 2024  | 80           | true     |
      | Calculus 2023 | 70           | true     |
    And the breakdown subject total of "Mathematics" is 150
    And the breakdown subject total of "Physics" is 80
    And the breakdown global total is 230

  Scenario: The totals match the subject and global leaderboards
    Given I login as "ana" with password "password"
    When I request the score breakdown of "ana"
    Then each breakdown subject total matches "ana" in that subject leaderboard
    And the breakdown global total matches "ana" in the global leaderboard

  Scenario: A retake does not change the counted score
    Given "ana" submitted these official attempts in order
      | test         | score |
      | Algebra 2024 | 100   |
    And I login as "ana" with password "password"
    When I request the score breakdown of "ana"
    Then the breakdown of subject "Mathematics" contains
      | test          | countedScore | counting |
      | Algebra 2024  | 80           | true     |
      | Calculus 2023 | 70           | true     |
    And the breakdown global total is 230

  @US-COM-11
  Scenario: A withdrawn official test is listed as not counting
    Given the official test "Calculus 2023" is withdrawn
    And I login as "ana" with password "password"
    When I request the score breakdown of "ana"
    Then the breakdown of subject "Mathematics" contains
      | test          | countedScore | counting |
      | Algebra 2024  | 80           | true     |
      | Calculus 2023 | 0            | false    |
    And the breakdown subject total of "Mathematics" is 80
    And the breakdown global total is 160

  Scenario: Attempts in progress and practice tests do not count
    Given "ana" has an official attempt in progress on "Algebra 2024"
    And "ana" submitted a practice test in "Mathematics" with score 50
    And I login as "ana" with password "password"
    When I request the score breakdown of "ana"
    Then the breakdown subject total of "Mathematics" is 150
    And the breakdown global total is 230

  Scenario: A student without attempts has an empty breakdown
    Given I login as "bea" with password "password"
    When I request the score breakdown of "bea"
    Then The response code is 200
    And the breakdown has no subjects
    And the breakdown global total is 0

  Scenario Outline: Only the owner can see their breakdown
    Given I login as "<requester>" with password "password"
    When I request the score breakdown of "ana"
    Then The response code is 403
    Examples:
      | requester |
      | bea       |
      | admin     |

  Scenario: A visitor must log in to see a breakdown
    Given I'm not logged in
    When I request the score breakdown of "ana"
    Then The response code is 401
