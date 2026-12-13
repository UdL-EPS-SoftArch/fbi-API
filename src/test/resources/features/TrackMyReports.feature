@US-EST-43
Feature: Track the status of my reports
  In order to know whether the problems I reported have been addressed
  As a user who submitted a report
  I want to see the status of my reports and be notified when they are closed

  Background:
    Given There is a registered user with username "tracking-author" and password "password" and email "tracking-author@sample.app"
    And There is a registered user with username "tracking-reporter" and password "password" and email "tracking-reporter@sample.app"
    And "tracking-author" has a published custom test "Report tracking test" with a question "Is it tracked?"
    And I login as "tracking-reporter" with password "password"

  Scenario: My reports show the date, target, reason and status, newest first
    Given I report the test "Report tracking test" with reason "INCORRECT" and description "Wrong answer"
    And I report a platform problem in category "BUG" with description "The results page stays blank"
    When I open my reports
    Then my reports in order are
      | target   | test                 | reason    | status  |
      | PLATFORM |                      | BUG       | PENDING |
      | TEST     | Report tracking test | INCORRECT | PENDING |
    And every report in my list has a creation date

  Scenario Outline: I am notified with the outcome when my report is closed
    Given I report the test "Report tracking test" with reason "INCORRECT" and description "Wrong answer"
    And the administrator has taken my report about "Report tracking test" to "IN_REVIEW"
    And the administrator moves my report about "Report tracking test" to "<status>" with comment "Checked"
    And I login as "tracking-reporter" with password "password"
    When I open my notification list
    Then my notification messages in order are '<message>'
    And the first notification links to "/my-reports"
    Examples:
      | status    | message                                                         |
      | RESOLVED  | Your report about "Report tracking test" was resolved: Checked  |
      | DISMISSED | Your report about "Report tracking test" was dismissed: Checked |

  Scenario: A closed platform problem is notified too
    Given I report a platform problem in category "ACCOUNT" with description "I cannot change my email"
    And the administrator moves my platform problem to "IN_REVIEW"
    And the administrator moves my platform problem to "RESOLVED" with comment "Checked"
    And I login as "tracking-reporter" with password "password"
    When I open my notification list
    Then my notification messages in order are "Your platform problem report was resolved: Checked"

  Scenario: Moving a report to review does not notify me
    Given I report the test "Report tracking test" with reason "INCORRECT" and description "Wrong answer"
    And the administrator has taken my report about "Report tracking test" to "IN_REVIEW"
    And I login as "tracking-reporter" with password "password"
    When I open my reports
    Then my reports in order are
      | target | test                 | reason    | status    |
      | TEST   | Report tracking test | INCORRECT | IN_REVIEW |
    And I have no notifications

  Scenario: Other users and the test author cannot see my report
    Given I report the test "Report tracking test" with reason "INAPPROPRIATE" and description "Offensive"
    And the administrator has taken my report about "Report tracking test" to "RESOLVED"
    When I login as "tracking-author" with password "password"
    Then my reports list is empty
    And I cannot open the report about "Report tracking test"
    And I have no notifications

  Scenario: A visitor cannot list reports
    Given I'm not logged in
    When I open my reports
    Then The response code is 401
