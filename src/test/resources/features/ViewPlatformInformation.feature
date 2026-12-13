@us-com-09
Feature: Access Report a Problem from the platform information
  In order to let the team know that something is not working
  As a platform user (visitor, student or administrator)
  I want to log in from the Report a Problem page before submitting a report

  Background:
    Given There is a registered user with username "user" and password "password" and email "user@sample.app"

  Scenario: A visitor cannot submit a report
    Given I'm not logged in
    When I report a platform problem with description "The page does not load"
    Then The response code is 401
    And The response has no body or redirect

  Scenario: Logging in from Report a Problem returns to that page
    Given I'm not logged in
    When I log in with "user@sample.app" and password "password" returning to "/report-a-problem"
    Then The response code is 201
    And I am sent back to the page "/report-a-problem"

  Scenario: A student can submit a report
    Given I login as "user" with password "password"
    When I report a platform problem with description "The page does not load"
    Then The response code is 201
