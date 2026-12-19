@US-ADM-12
Feature: Publish an official test
  In order that students can take it and its results count toward the leaderboards
  As an administrator
  I want to publish an official draft, confirming it when it has not been validated

  Scenario: An unvalidated official draft is published only after the administrator confirms the warning
    Given There is a subject named "Publication subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Unvalidated exam" in subject "Publication subject"
    And I add 5 valid questions worth 1 points each to test "Unvalidated exam"
    When I publish the test "Unvalidated exam" with public visibility "true"
    Then The response code is 400
    And The error message is "This official test has not been validated; confirm to publish it anyway"
    When I publish the unvalidated test "Unvalidated exam" confirming the warning
    Then The response code is 200
    And The test "Unvalidated exam" has status "PUBLISHED"

  Scenario: A validated official draft is published without a warning
    Given There is a subject named "Publication subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Validated exam" in subject "Publication subject"
    And I add 5 valid questions worth 1 points each to test "Validated exam"
    And I mark test "Validated exam" as validated
    When I publish the test "Validated exam" with public visibility "true"
    Then The response code is 200
    And The test "Validated exam" has status "PUBLISHED"
