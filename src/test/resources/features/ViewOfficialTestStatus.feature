@US-ADM-14
Feature: View official test status
  In order to control the availability of official tests
  As an administrator
  I want to see the status of each official test, filter by it and read its status history

  Scenario: The official tests list shows, filters and sorts by status, and each test has a status history
    Given There is a subject named "Status subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Draft exam" in subject "Status subject"
    And I have a draft "OFFICIAL" test "Live exam" in subject "Status subject"
    And I add 5 valid questions worth 1 points each to test "Live exam"
    And I mark test "Live exam" as validated
    And I publish the test "Live exam" with public visibility "true"
    And I withdraw the official test "Live exam" confirming it
    And I publish the test "Live exam" with public visibility "true"
    When I list the official tests
    Then The response code is 200
    And The official tests listed with their status are "Draft exam:DRAFT, Live exam:PUBLISHED"
    When I list the official tests with status "PUBLISHED"
    Then The official tests listed with their status are "Live exam:PUBLISHED"
    When I list the official tests sorted by last change
    Then The official tests listed with their status are "Live exam:PUBLISHED, Draft exam:DRAFT"
    When I open the status history of the test "Live exam"
    Then The status history is "TEST_PUBLISHED, TEST_WITHDRAWN, TEST_PUBLISHED" by "admin" with a date
    Given I login as "demo" with password "password"
    When I list the official tests
    Then The response code is 403
