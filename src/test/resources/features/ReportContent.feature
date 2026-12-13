@US-EST-32
Feature: Report content
  In order to let the administration team review problems in a test
  As an authenticated user
  I want to report a test, or one of its questions, as incorrect, duplicated or inappropriate

  Background:
    Given There is a registered user with username "reporter" and password "password" and email "reporter@sample.app"
    And There is a registered user with username "author" and password "password" and email "author@sample.app"
    And "author" has a published custom test "SQL basics" with a question "Which clause filters rows?"

  Scenario Outline: A user reports a published test with one of the allowed reasons
    Given I login as "reporter" with password "password"
    When I report the test "SQL basics" with reason "<reason>" and description "Question 3 marks the wrong answer"
    Then The response code is 201
    And my report about "SQL basics" is "PENDING" with reason "<reason>"
    Examples:
      | reason        |
      | INCORRECT     |
      | DUPLICATED    |
      | INAPPROPRIATE |
      | OTHER         |

  Scenario: A user reports a question of a published test without a description
    Given I login as "reporter" with password "password"
    When I report the question "Which clause filters rows?" of "SQL basics" with reason "INCORRECT"
    Then The response code is 201
    And my report about "SQL basics" is "PENDING" with reason "INCORRECT"

  Scenario: The report appears in my reports and in the administrators' queue
    Given I login as "reporter" with password "password"
    And I report the test "SQL basics" with reason "INCORRECT" and description "Wrong answer"
    When I list my reports
    Then the reports list contains a report about "SQL basics"
    Given I login as "admin" with password "password"
    When I list the reports with status "PENDING"
    Then the reports list contains a report about "SQL basics"

  Scenario: A reason outside the allowed list is rejected
    Given I login as "reporter" with password "password"
    When I report the test "SQL basics" with reason "BORING" and description "I did not like it"
    Then The response code is 400

  Scenario: A test that is not published cannot be reported
    Given "author" has a draft custom test "SQL draft"
    And I login as "reporter" with password "password"
    When I report the test "SQL draft" with reason "INCORRECT" and description "Wrong answer"
    Then The response code is 400

  Scenario: A question must belong to the reported test
    Given "author" has a published custom test "SQL advanced" with a question "What does a JOIN do?"
    And I login as "reporter" with password "password"
    When I report the question "What does a JOIN do?" of "SQL basics" with reason "INCORRECT"
    Then The response code is 400

  Scenario: A test with an open report from me cannot be reported again
    Given I login as "reporter" with password "password"
    And I report the test "SQL basics" with reason "INCORRECT" and description "Wrong answer"
    When I report the test "SQL basics" with reason "DUPLICATED" and description "Same as another test"
    Then The response code is 409
    And The error message is "This test is already reported"

  Scenario: A test can be reported again once my previous report is closed
    Given I login as "reporter" with password "password"
    And I report the test "SQL basics" with reason "INCORRECT" and description "Wrong answer"
    And the administrator resolves my report about "SQL basics"
    And I login as "reporter" with password "password"
    When I report the test "SQL basics" with reason "INCORRECT" and description "Still wrong"
    Then The response code is 201

  Scenario: I cannot report my own test
    Given I login as "author" with password "password"
    When I report the test "SQL basics" with reason "INCORRECT" and description "Wrong answer"
    Then The response code is 403

  Scenario: A visitor must log in to report a test
    Given I'm not logged in
    When I report the test "SQL basics" with reason "INCORRECT" and description "Wrong answer"
    Then The response code is 401
