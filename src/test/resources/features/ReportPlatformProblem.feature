@US-EST-33
Feature: Report a platform problem
  In order to get problems in the operation of the platform corrected
  As an authenticated user
  I want to report a platform problem with a category, a description, the page and a screenshot

  Background:
    Given There is a registered user with username "problem-reporter" and password "password" and email "problem-reporter@sample.app"
    And I login as "problem-reporter" with password "password"

  Scenario Outline: A problem with a category gets a reference number
    When I report a platform problem in category "<category>" with description "The results page stays blank"
    Then The response code is 201
    And the response gives the reference number of my platform problem
    And my platform problem is "PENDING" in category "<category>"
    Examples:
      | category |
      | BUG      |
      | ACCOUNT  |
      | OTHER    |

  Scenario: The page and a screenshot are stored, and the description is optional
    When I report a platform problem in category "BUG" on page "/my-results" with a "png" screenshot of 100 KB
    Then The response code is 201
    And my platform problem has the page "/my-results" and a screenshot

  Scenario: The problem appears in my reports and in the administrators' queue
    Given I report a platform problem in category "BUG" with description "The results page stays blank"
    When I list my reports
    Then the reports list contains my platform problem
    Given I login as "admin" with password "password"
    When I list the reports with status "PENDING"
    Then the reports list contains my platform problem

  Scenario: A category outside the allowed list is rejected
    When I report a platform problem in category "CRASH" with description "Everything is broken"
    Then The response code is 400

  Scenario Outline: Only images up to 5 MB are accepted as screenshots
    When I report a platform problem in category "BUG" on page "/my-results" with a "<type>" screenshot of <size> KB
    Then The response code is 400
    Examples:
      | type | size |
      | pdf  | 100  |
      | png  | 5121 |

  @ratelimit
  # The daily limit is 5 (Rate-Limiting.md); the scenario lowers it, like RateLimiting.feature
  Scenario: The daily limit applies to platform problems, not to reports about tests
    Given The "platform-reports" rate limit is 2 requests per 86400 seconds
    And I report 2 platform problems
    When I report a platform problem in category "BUG" with description "One more"
    Then The response code is 429
    And The response has a Retry-After of 86400 seconds
    And The error code is "TOO_MANY_REQUESTS"
    Given "admin" has a published custom test "Platform limit test" with a question "Is this counted?"
    When I report the test "Platform limit test" with reason "INCORRECT" and description "Wrong answer"
    Then The response code is 201
