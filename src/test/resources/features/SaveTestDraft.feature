@US-EST-10
Feature: Save a custom test as a draft
  Authors can save incomplete work and return to it later.

  Background:
    Given There is a subject named "Draft editing practice"
    And I sign in as a custom test author with role "STUDENT"

  Scenario: The author saves an incomplete draft and continues editing in a later session
    When I create a test "SQL draft to resume" in subject "Draft editing practice" with difficulty "EASY" and tags "sql"
    Then The response code is 201
    When I add a question to test "SQL draft to resume" worth 2 points with 0 options, 0 of them correct
    And I add the option "INNER JOIN" to the question of test "SQL draft to resume"
    Then The response code is 201
    When I add the option "LEFT JOIN" to the question of test "SQL draft to resume"
    Then The response code is 201
    When I patch the details of "SQL draft to resume" with:
      """
      {"description":"Review the join examples"}
      """
    Then The response code is 204
    And The test "SQL draft to resume" has status "DRAFT"

    Given I'm not logged in
    And I sign back in as the custom test author
    When I filter My tests by "DRAFT" on page 0 of size 10 sorted by title
    Then The response code is 200
    And My tests lists only "SQL draft to resume" with status "DRAFT"
    When I reopen the draft from My tests
    Then The response code is 200
    And The reopened test is a private draft with description "Review the join examples"
    When I open the question of draft "SQL draft to resume"
    Then The response code is 200
    And The question reads "Question worth 2" and is worth 2 points
    When I retrieve option 1 of question 1 of test "SQL draft to resume" with the answer key
    Then The response code is 200
    And The retrieved draft option reads "INNER JOIN" and has no correct mark
    When I retrieve option 2 of question 1 of test "SQL draft to resume" with the answer key
    Then The response code is 200
    And The retrieved draft option reads "LEFT JOIN" and has no correct mark
    When I mark option 2 of question 1 of test "SQL draft to resume" as correct
    Then The response code is 200
    When I retrieve option 2 of question 1 of test "SQL draft to resume" with the answer key
    Then The response code is 200
    And The retrieved option is shown as correct
    And The test "SQL draft to resume" has status "DRAFT"

  Scenario: A saved draft is hidden from other students and visitors
    Given There is a registered user with username "draft-reader" and password "password" and email "draft-reader@example.test"
    When I create a test "SQL draft kept private" in subject "Draft editing practice" with difficulty "EASY" and tags "sql"
    Then The response code is 201
    When I add a question to test "SQL draft kept private" worth 1 points with 0 options, 0 of them correct
    And I add the option "INNER JOIN" to the question of test "SQL draft kept private"
    Then The response code is 201
    When I patch the details of "SQL draft kept private" with:
      """
      {"description":"Example still in progress"}
      """
    Then The response code is 204

    Given I login as "draft-reader" with password "password"
    When I open the detail page of the test "SQL draft kept private"
    Then The response code is 404
    When I open the question of draft "SQL draft kept private"
    Then The response code is 404
    When I retrieve option 1 of question 1 of test "SQL draft kept private" with the answer key
    Then The response code is 404
    When I open My tests
    Then The response code is 200
    And My tests has 0 matching tests
    When I search the catalog with "text=SQL draft kept private"
    Then The response code is 200
    And The catalog has no results

    Given I'm not logged in
    When I open the detail page of the test "SQL draft kept private"
    Then The response code is 404

    Given I login as "admin" with password "password"
    When I open the detail page of the test "SQL draft kept private"
    Then The response code is 200
    When I open the question of draft "SQL draft kept private"
    Then The response code is 200
    When I retrieve option 1 of question 1 of test "SQL draft kept private" with the answer key
    Then The response code is 200
