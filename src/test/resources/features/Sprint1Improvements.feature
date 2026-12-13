@sprint1-fixes
Feature: Improvements from the Sprint 1 review
  In order to keep visibility rules and the public API consistent
  As the development team
  We want the issues found in the Sprint 1 review to stay fixed

  Background:
    Given There is a subject named "Sprint Fixes"
    And There is a registered user with username "fixes-student" and password "password" and email "fixes-student@sample.app"

  Scenario: A published official test without author shows its questions and options
    Given there is a published public official test "Authorless exam" without author with 1 question of 2 options
    And I login as "fixes-student" with password "password"
    When I list the questions of the test "Authorless exam"
    Then The response code is 200
    And the listed questions are 1
    When I list the options of the first question of the test "Authorless exam"
    Then The response code is 200
    And the listed options are 2

  Scenario: Whether a username exists is not exposed through the API
    Given I login as "fixes-student" with password "password"
    When I check through the API whether the username "admin" exists
    Then The response code is 404
