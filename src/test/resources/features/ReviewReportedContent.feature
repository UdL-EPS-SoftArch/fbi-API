@US-ADM-20
Feature: Review reported content
  In order to decide whether reported content should be corrected or withdrawn
  As an administrator
  I want a queue of the content reports grouped by test, with filters by reason and status

  Background:
    Given There is a registered user with username "queue-author" and password "password" and email "queue-author@sample.app"
    And There is a registered user with username "queue-ana" and password "password" and email "queue-ana@sample.app"
    And There is a registered user with username "queue-bea" and password "password" and email "queue-bea@sample.app"
    And "queue-author" has a published custom test "Queue test A" with a question "What is a JOIN?"
    And "queue-author" has a published custom test "Queue test B" with a question "What is a router?"
    And I login as "queue-ana" with password "password"
    And I report the test "Queue test A" with reason "INCORRECT" and description "Wrong answer"
    And I report the test "Queue test B" with reason "INAPPROPRIATE" and description "Offensive"
    And I report a platform problem in category "BUG" with description "Not content"
    And I login as "queue-bea" with password "password"
    And I report the question "What is a JOIN?" of "Queue test A" with reason "DUPLICATED"

  Scenario: The queue groups content reports by test, newest first within each test
    Given I login as "admin" with password "password"
    When I open the content report queue
    Then the queue for the tests of "queue-author" is
      | test         | question        | reason        | reporter  | status  |
      | Queue test A | What is a JOIN? | DUPLICATED    | queue-bea | PENDING |
      | Queue test A |                 | INCORRECT     | queue-ana | PENDING |
      | Queue test B |                 | INAPPROPRIATE | queue-ana | PENDING |
    And every report in the queue has a creation date

  Scenario Outline: The queue can be filtered by reason, status or both
    Given the administrator has taken my report about "Queue test B" to "IN_REVIEW"
    When I open the content report queue with <filter>
    Then the queue for the tests of "queue-author" is
      | test   | question   | reason   | reporter   | status   |
      | <test> | <question> | <reason> | <reporter> | <status> |
    Examples:
      | filter                                     | test         | question        | reason        | reporter  | status    |
      | reason "DUPLICATED"                        | Queue test A | What is a JOIN? | DUPLICATED    | queue-bea | PENDING   |
      | status "IN_REVIEW"                         | Queue test B |                 | INAPPROPRIATE | queue-ana | IN_REVIEW |
      | reason "INCORRECT" and status "PENDING"    | Queue test A |                 | INCORRECT     | queue-ana | PENDING   |

  Scenario: A report taken into review shows as in review to other administrators
    Given There is a registered user with username "queue-moderator" and password "password" and email "queue-moderator@sample.app"
    And The account "queue-moderator" is an administrator
    And the administrator has taken my report about "Queue test A" to "IN_REVIEW"
    When I login as "queue-moderator" with password "password"
    And I open the content report queue with status "IN_REVIEW"
    Then the queue for the tests of "queue-author" is
      | test         | question        | reason     | reporter  | status    |
      | Queue test A | What is a JOIN? | DUPLICATED | queue-bea | IN_REVIEW |

  Scenario: Only administrators can open the queue
    When I open the content report queue
    Then The response code is 403
    Given I'm not logged in
    When I open the content report queue
    Then The response code is 401
