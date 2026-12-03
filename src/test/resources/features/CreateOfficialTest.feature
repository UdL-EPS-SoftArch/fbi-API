@US-ADM-08
Feature: Create an official test
  In order to give students validated content based on exams or official material
  As an administrator
  I want to create an official test with its metadata

  Scenario: Only an administrator creates an official draft, hidden from students
    Given There is a subject named "Official subject"
    And I login as "demo" with password "password"
    When I submit the official test "Databases final" in subject "Official subject" for year "2025"
    Then The response code is 403
    When I login as "admin" with password "password"
    And I submit the official test "Databases final" in subject "Official subject" for year ""
    Then The response code is 400
    And The error message is "An official test needs a year"
    When I submit the official test "Databases final" in subject "Official subject" for year "2025"
    Then The response code is 201
    And The test "Databases final" has status "DRAFT"
    And The test "Databases final" is an official test of 2025 with the submitted metadata
    When I login as "demo" with password "password"
    And I open the detail page of the test "Databases final"
    Then The response code is 404
