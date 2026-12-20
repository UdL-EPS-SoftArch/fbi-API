@US-ADM-21
Feature: Remove inappropriate content
  In order to maintain the quality of the platform
  As an administrator
  I want to withdraw a student's test for moderation, resolving the reports about it

  Scenario: Withdrawing a reported custom test resolves its reports and notifies their reporters
    Given There is a registered user with username "reporter" and password "password" and email "reporter@sample.app"
    And There is a registered user with username "author" and password "password" and email "author@sample.app"
    And "author" has a published custom test "Reported quiz" with a question "Reported question?"
    And I login as "reporter" with password "password"
    And I report the test "Reported quiz" with reason "INAPPROPRIATE" and description "Offensive wording"
    And I login as "admin" with password "password"
    When the administrator withdraws the test "Reported quiz" with reason "Offensive wording"
    Then The response code is 200
    When I login as "reporter" with password "password"
    Then my report about "Reported quiz" is "RESOLVED" with reason "INAPPROPRIATE"
    When I open my notifications
    Then The response code is 200
    And my notifications include the resolution of my report about "Reported quiz"
    When I open the test "Reported quiz" by its link
    Then The response code is 404
    When I start an attempt on the test "Reported quiz" through its link
    Then The response code is 400
