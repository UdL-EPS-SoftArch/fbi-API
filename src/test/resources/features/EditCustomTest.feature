@US-EST-08
Feature: Edit the details of my custom test

  Background:
    Given There is a subject named "Custom test editing"
    And There is a registered user with username "custom-editor-guest" and password "password" and email "custom-editor-guest@example.test"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Reusable practice" in subject "Custom test editing"
    And I add 5 valid questions worth 1 points each to test "Reusable practice"

  Scenario: Only the author can read the submitted attempt count
    When I publish the test "Reusable practice" with public visibility "true"
    Then The response code is 200
    Given I login as "custom-editor-guest" with password "password"
    And I have an older submitted result on "Reusable practice"
    When I start an attempt on the test "Reusable practice" through its link
    Then The response code is 201
    When I open the custom editor information for "Reusable practice"
    Then The response code is 403
    When I patch the details of "Reusable practice" with:
      """
      {"title":"Someone else's change"}
      """
    Then The response code is 403
    Given I'm not logged in
    When I open the custom editor information for "Reusable practice"
    Then The response code is 401
    Given I login as "demo" with password "password"
    When I open the custom editor information for "Reusable practice"
    Then The response code is 200
    And the custom editor reports 1 submitted attempts

  Scenario: Removing required details from a published test returns the checklist
    When I publish the test "Reusable practice" with public visibility "true"
    Then The response code is 200
    When I patch the details of "Reusable practice" with:
      """
      {"title":"   ","subject":null}
      """
    Then The response code is 400
    And the edit reports publication validation errors
    And The publication failures for test "Reusable practice" are exactly
      | code             | field   | question |
      | TITLE_REQUIRED   | title   |          |
      | SUBJECT_REQUIRED | subject |          |
    And The test "Reusable practice" has status "PUBLISHED"
    And The test "Reusable practice" belongs to the subject "Custom test editing"

  Scenario: Another student's draft stays hidden
    Given I login as "custom-editor-guest" with password "password"
    When I open the custom editor information for "Reusable practice"
    Then The response code is 404
