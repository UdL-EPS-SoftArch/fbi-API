@US-EST-07
Feature: Create a custom test
  In order to practice with content adapted to my needs
  As an authenticated user
  I want to create a custom test associated with a subject

  # Difficulty and tags (SearchTests.feature) and archived subjects (DeleteSubject.feature) are covered elsewhere
  Scenario: A new custom test is a private draft of its author
    Given There is a registered user with username "classmate" and password "password" and email "classmate@sample.app"
    And I login as "demo" with password "password"
    When I create a test "My SQL practice" in subject "Practice subject" with difficulty "EASY" and tags "sql"
    Then The response code is 201
    And The test "My SQL practice" has status "DRAFT"
    And The test "My SQL practice" is a private custom test authored by "demo"
    When I login as "classmate" with password "password"
    And I open the detail page of the test "My SQL practice"
    Then The response code is 404
