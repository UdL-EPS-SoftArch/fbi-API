@US-EST-48
Feature: Delete my account
  In order to exercise my right to erasure
  As a student
  I want to delete my account and personal data while past results stay consistent

  Background:
    Given There is a subject named "Erasure Maths"
    And There is a subject named "Deletion Chemistry"
    And There is a registered user with username "leaving" and password "password" and email "leaving@sample.app"
    And There is a registered user with username "staying" and password "password" and email "staying@sample.app"

  Scenario: Confirming with my password deletes my account and personal data
    Given I login as "leaving" with password "password"
    When I delete my account confirming the password "password"
    Then The response code is 201
    And the account "leaving" can no longer log in
    And no personal data of the deleted account "leaving" remains

  Scenario: A wrong password keeps my account
    Given I login as "leaving" with password "password"
    When I delete my account confirming the password "wrong-password"
    Then The response code is 400
    And The error message is "The password is incorrect"
    And the account "leaving" can still log in with password "password"

  Scenario: My past leaderboard entries are shown as "Deleted user"
    Given "leaving" has a subject leaderboard entry of 12 points in "Erasure Maths"
    And I login as "leaving" with password "password"
    When I delete my account confirming the password "password"
    Then The response code is 201
    And the subject leaderboard of "Erasure Maths" shows "Deleted user" with score 12

  Scenario: My unattempted custom tests are deleted and attempted ones become private
    Given "leaving" has a published custom test "Erasure Unused Quiz" with 2 questions
    And "leaving" has a published custom test "Erasure Shared Quiz" with 2 questions
    And "staying" has an attempt with status "SUBMITTED" on test "Erasure Shared Quiz"
    And I login as "leaving" with password "password"
    When I delete my account confirming the password "password"
    Then The response code is 201
    And The test "Erasure Unused Quiz" no longer exists
    And The test "Erasure Shared Quiz" still exists with 1 attempt(s)
    And the test "Erasure Shared Quiz" is private and its author is shown as "Deleted user"

  Scenario: The last administrator cannot delete their account
    Given I login as "admin" with password "password"
    When I delete my account confirming the password "password"
    Then The response code is 409
    And The error message is "The last administrator cannot delete their account"
    And the account "admin" can still log in with password "password"

  Scenario: An administrator can delete their account while another administrator remains
    Given The account "leaving" is an administrator
    And I login as "leaving" with password "password"
    When I delete my account confirming the password "password"
    Then The response code is 201
    And the account "leaving" can no longer log in

  Scenario: An account cannot be removed without confirming the password
    Given I login as "leaving" with password "password"
    When I try to delete the user "leaving" directly
    Then The response code is 405
    And the account "leaving" can still log in with password "password"
