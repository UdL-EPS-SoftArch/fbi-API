@US-EST-38
Feature: Set the visibility of my custom test
  In order to control who can discover and take my practice content
  As the author of a custom test
  I want to choose whether my published test is public or private

  # A test withdrawn by moderation cannot be changed by its author (MyTestStatus.feature)
  Scenario: A custom test is public by default and can be hidden without losing attempts
    Given There is a registered user with username "linkholder" and password "password" and email "linkholder@sample.app"
    And There is a subject named "Visibility subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Kept private quiz" in subject "Visibility subject"
    And I add 5 valid questions worth 1 points each to test "Kept private quiz"
    When I publish the test "Kept private quiz" with public visibility "false"
    Then The response code is 200
    And The test "Kept private quiz" is not listed in "catalog"
    Given I have a draft "CUSTOM" test "Shared quiz" in subject "Visibility subject"
    And I add 5 valid questions worth 1 points each to test "Shared quiz"
    When I publish the test "Shared quiz" without choosing a visibility
    Then The response code is 200
    And The test "Shared quiz" is discoverable by others
    When I set the visibility of the test "Shared quiz" to "private"
    Then The response code is 200
    And The test "Shared quiz" is hidden from others
    When I login as "linkholder" with password "password"
    And I start an attempt on the test "Shared quiz" through its link
    Then The response code is 201
    When I login as "demo" with password "password"
    And I set the visibility of the test "Shared quiz" to "public"
    Then The response code is 200
    And The test "Shared quiz" is discoverable by others
    And The test "Shared quiz" still has 1 stored attempt
