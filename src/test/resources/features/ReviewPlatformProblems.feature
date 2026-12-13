@US-ADM-29
Feature: Review general platform problems
  In order to handle technical incidents alongside content moderation
  As an administrator
  I want a queue of platform problems, grouped by page, with filters by category and status

  Background:
    Given There is a registered user with username "platform-author" and password "password" and email "platform-author@sample.app"
    And There is a registered user with username "platform-ana" and password "password" and email "platform-ana@sample.app"
    And There is a registered user with username "platform-bea" and password "password" and email "platform-bea@sample.app"
    And "platform-author" has a published custom test "Platform queue test" with a question "Is it content?"
    And I login as "platform-ana" with password "password"
    And I report a platform problem in category "BUG" on page "/platform-results" with description "Blank page"
    And I report a platform problem in category "ACCOUNT" on page "/platform-profile" with description "Cannot change email"
    And I report the test "Platform queue test" with reason "INCORRECT" and description "Not a platform problem"
    And I login as "platform-bea" with password "password"
    And I report a platform problem in category "BUG" on page "/platform-results" with a "png" screenshot of 10 KB

  Scenario: The queue groups platform problems by page and counts recent problems on the same page
    Given I login as "admin" with password "password"
    When I open the platform problem queue
    Then the platform problem queue from "platform-ana" and "platform-bea" is
      | page              | category | description         | screenshot | reporter     | status  | same page |
      | /platform-profile | ACCOUNT  | Cannot change email | no         | platform-ana | PENDING | 1         |
      | /platform-results | BUG      |                     | yes        | platform-bea | PENDING | 2         |
      | /platform-results | BUG      | Blank page          | no         | platform-ana | PENDING | 2         |
    And every problem in the platform problem queue has a creation date

  Scenario: Problems on the same page more than an hour apart are not counted together
    Given the platform problem of "platform-ana" on page "/platform-results" was reported 2 hours ago
    And I login as "admin" with password "password"
    When I open the platform problem queue
    Then the platform problem queue from "platform-ana" and "platform-bea" is
      | page              | reporter     | same page |
      | /platform-profile | platform-ana | 1         |
      | /platform-results | platform-bea | 1         |
      | /platform-results | platform-ana | 1         |

  Scenario Outline: The queue can be filtered by category, status or both
    Given the administrator moves my platform problem to "IN_REVIEW"
    When I open the platform problem queue with <filter>
    Then the platform problem queue from "platform-ana" and "platform-bea" is
      | page   | category   | reporter   | status   |
      | <page> | <category> | <reporter> | <status> |
    Examples:
      | filter                                | page              | category | reporter     | status    |
      | category "ACCOUNT"                    | /platform-profile | ACCOUNT  | platform-ana | PENDING   |
      | status "IN_REVIEW"                    | /platform-results | BUG      | platform-bea | IN_REVIEW |
      | category "BUG" and status "PENDING"   | /platform-results | BUG      | platform-ana | PENDING   |

  Scenario: Platform problems follow the report lifecycle
    When the administrator moves my platform problem to "RESOLVED" with comment "Server restarted"
    Then The response code is 409
    When the administrator moves my platform problem to "IN_REVIEW"
    And the administrator moves my platform problem to "RESOLVED" with comment "Server restarted"
    Then The response code is 200
    When I open the platform problem queue with status "RESOLVED"
    Then the platform problem queue from "platform-ana" and "platform-bea" is
      | page              | reporter     | status   | comment          |
      | /platform-results | platform-bea | RESOLVED | Server restarted |

  Scenario: Only administrators can open the queue
    When I open the platform problem queue
    Then The response code is 403
    Given I'm not logged in
    When I open the platform problem queue
    Then The response code is 401
