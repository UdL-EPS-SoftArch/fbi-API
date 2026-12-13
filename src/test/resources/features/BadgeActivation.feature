@US-ADM-27
Feature: Activate or deactivate badges
  Background:
    Given the following published official tests for a student
      | test        | type     | question scores |
      | Badge exam  | OFFICIAL | 2               |
      | Follow-up   | OFFICIAL | 2               |
    And there is an active badge named "Test finisher"

  Scenario: A deactivated badge is no longer awarded
    Given I login as "admin" with password "password"
    When I set the badge "Test finisher" isActive to false
    Then The response code is 200
    And the badge "Test finisher" has isActive false
    When "student" submits "Badge exam" with correct answers to questions "1" as "first result"
    Then the award count for the student's badge "Test finisher" is 0

  Scenario: A student keeps and can still see an earned badge after deactivation
    Given "student" submits "Badge exam" with correct answers to questions "1" as "first result"
    And I remember the student's award for the badge "Test finisher"
    And I login as "admin" with password "password"
    When I set the badge "Test finisher" isActive to false
    Then The response code is 200
    And the badge "Test finisher" has isActive false
    When I read the student's earned badges
    Then The response code is 200
    And the same award for the badge "Test finisher" is listed

  Scenario: Reactivation makes an eligible student earn the badge at the next evaluation
    Given I login as "admin" with password "password"
    When I set the badge "Test finisher" isActive to false
    Then The response code is 200
    When "student" submits "Badge exam" with correct answers to questions "1" as "first result"
    Then the award count for the student's badge "Test finisher" is 0
    Given I login as "admin" with password "password"
    When I set the badge "Test finisher" isActive to true
    Then The response code is 200
    And the badge "Test finisher" has isActive true
    And the award count for the student's badge "Test finisher" is 0
    When "student" submits "Follow-up" with correct answers to questions "1" as "next result"
    Then the award count for the student's badge "Test finisher" is 1

  Scenario: A student who never earned a deactivated badge does not see it in the requirements list
    Given there is an active badge named "Available badge"
    And I login as "admin" with password "password"
    When I set the badge "Test finisher" isActive to false
    Then The response code is 200
    And the award count for the student's badge "Test finisher" is 0
    When I read the badge requirements as the student
    Then The response code is 200
    And the requirements include "Available badge" and omit "Test finisher"

  Scenario: A student cannot change badge activation
    Given I log in as the badge student
    When I set the badge "Test finisher" isActive to false
    Then The response code is 403
    And the badge "Test finisher" has isActive true
