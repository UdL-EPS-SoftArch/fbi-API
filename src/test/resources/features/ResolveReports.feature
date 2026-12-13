@US-ADM-28
Feature: Resolve or dismiss submitted reports
  In order to give every reported problem a traceable outcome
  As an administrator
  I want to move reports through their permitted states and record who closed them, when and why

  Background:
    Given There is a registered user with username "resolution-author" and password "password" and email "resolution-author@sample.app"
    And There is a registered user with username "resolution-reporter" and password "password" and email "resolution-reporter@sample.app"
    And "resolution-author" has a published custom test "Resolution test" with a question "Is it fixed?"
    And I login as "resolution-reporter" with password "password"
    And I report the test "Resolution test" with reason "INCORRECT" and description "Wrong answer"

  Scenario: Starting work on a pending report puts it in review
    When the administrator moves my report about "Resolution test" to "IN_REVIEW"
    Then The response code is 200
    And the report is "IN_REVIEW" and not closed

  Scenario Outline: A report in review is closed with a comment and the reporter is notified
    Given the administrator has taken my report about "Resolution test" to "IN_REVIEW"
    When the administrator moves my report about "Resolution test" to "<status>" with comment "Fixed the answer"
    Then The response code is 200
    And the report is "<status>", closed by "admin" with comment "Fixed the answer"
    Given I login as "resolution-reporter" with password "password"
    When I open my notification list
    Then my notification messages in order are '<message>'
    Examples:
      | status    | message                                                       |
      | RESOLVED  | Your report about "Resolution test" was resolved: Fixed the answer  |
      | DISMISSED | Your report about "Resolution test" was dismissed: Fixed the answer |

  Scenario: A pending report can be dismissed directly
    When the administrator moves my report about "Resolution test" to "DISMISSED" with comment "Not a problem"
    Then The response code is 200
    And the report is "DISMISSED", closed by "admin" with comment "Not a problem"

  Scenario Outline: Transitions outside the lifecycle are rejected
    Given the administrator has taken my report about "Resolution test" to "<from>"
    When the administrator moves my report about "Resolution test" to "<to>" with comment "Try anyway"
    Then The response code is 409
    And the report is still "<from>"
    Examples:
      | from      | to        |
      | PENDING   | RESOLVED  |
      | IN_REVIEW | PENDING   |
      | RESOLVED  | PENDING   |
      | DISMISSED | IN_REVIEW |

  Scenario: A report cannot be closed without a comment
    Given the administrator has taken my report about "Resolution test" to "IN_REVIEW"
    When the administrator moves my report about "Resolution test" to "RESOLVED"
    Then The response code is 400
    And the report is still "IN_REVIEW"

  Scenario: Platform problems follow the same lifecycle
    Given I report a platform problem in category "BUG" with description "The results page stays blank"
    When the administrator moves my platform problem to "RESOLVED" with comment "Fixed"
    Then The response code is 409
    When the administrator moves my platform problem to "IN_REVIEW"
    And the administrator moves my platform problem to "RESOLVED" with comment "Fixed the page"
    Then The response code is 200
    And the report is "RESOLVED", closed by "admin" with comment "Fixed the page"
    Given I login as "resolution-reporter" with password "password"
    When I open my notification list
    Then my notification messages in order are "Your platform problem report was resolved: Fixed the page"
