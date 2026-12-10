@US-EST-40
Feature: Delete my custom test only when nobody has attempted it
  In order to manage my content without destroying results stored in other users' histories
  As the author of a custom test (student or administrator)
  I want to delete a test nobody has attempted, or make an attempted test private instead

  Background:
    Given There is a subject named "Deletion Chemistry"
    And There is a registered user with username "author" and password "password" and email "author@sample.app"
    And There is a registered user with username "student" and password "password" and email "student@sample.app"

  Scenario: The author deletes a custom test without attempts, together with its questions
    Given "author" has a published custom test "Unused Quiz" with 2 questions
    And I login as "author" with password "password"
    When I delete the test "Unused Quiz"
    Then The response code is 204
    And The test "Unused Quiz" no longer exists
    And The test "Unused Quiz" has no questions left

  Scenario: Previews of the author do not count as attempts
    Given "author" has a published custom test "Previewed Quiz" with 2 questions
    And "author" has previewed the test "Previewed Quiz"
    And I login as "author" with password "password"
    When I delete the test "Previewed Quiz"
    Then The response code is 204
    And The test "Previewed Quiz" no longer exists

  Scenario Outline: A test with an attempt <status> cannot be deleted
    Given "author" has a published custom test "Popular Quiz" with 2 questions
    And "student" has an attempt with status "<status>" on test "Popular Quiz"
    And I login as "author" with password "password"
    When I delete the test "Popular Quiz"
    Then The response code is 409
    And The error message is "This test cannot be deleted because it has 1 attempt; make it private instead"
    And The test "Popular Quiz" still exists with 1 attempt(s)

    Examples:
      | status      |
      | IN_PROGRESS |
      | SUBMITTED   |
      | ABANDONED   |

  Scenario: The author makes the attempted test private instead and keeps its results
    Given "author" has a published custom test "Shared Quiz" with 2 questions
    And "student" has an attempt with status "SUBMITTED" on test "Shared Quiz"
    And I login as "author" with password "password"
    When I make the test "Shared Quiz" private
    Then The response code is 200
    And The test "Shared Quiz" is private
    And The test "Shared Quiz" still exists with 1 attempt(s)

  Scenario: An administrator cannot delete another user's test that has attempts
    Given "author" has a published custom test "Admin Target" with 2 questions
    And "student" has an attempt with status "SUBMITTED" on test "Admin Target"
    And I login as "admin" with password "password"
    When I delete the test "Admin Target"
    Then The response code is 409
    And The test "Admin Target" still exists with 1 attempt(s)

  Scenario: A user who is not the author cannot delete the test
    Given "author" has a published custom test "Foreign Quiz" with 2 questions
    And I login as "student" with password "password"
    When I delete the test "Foreign Quiz"
    Then The response code is 403
    And The test "Foreign Quiz" still exists with 0 attempt(s)
