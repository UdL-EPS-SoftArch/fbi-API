@US-ADM-09
Feature: Assign an official test to a subject
  In order that students find official tests and their results count in the right leaderboard
  As an administrator
  I want to associate each official test with its subject

  Scenario: The subject of an official test can only change while it has no results
    Given There is a subject named "Original subject"
    And There is a subject named "New subject"
    And There is an archived subject with name "Retired subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Movable exam" in subject "Original subject"
    When I change the subject of the test "Movable exam" to "Retired subject"
    Then The response code is 409
    And The error message is "Tests cannot be moved to an archived subject"
    When I change the subject of the test "Movable exam" to "New subject"
    Then The response code is 200
    And The test "Movable exam" belongs to the subject "New subject"
    Given A student has submitted the test "Movable exam"
    When I change the type of the test "Movable exam" to "CUSTOM"
    Then The response code is 409
    And The error message is "The type of a test cannot be changed once it has recorded results"
    When I change the subject of the test "Movable exam" to "Original subject"
    Then The response code is 409
    And The error message is "The subject of an official test cannot be changed once it has recorded results"
    And The test "Movable exam" belongs to the subject "New subject"
