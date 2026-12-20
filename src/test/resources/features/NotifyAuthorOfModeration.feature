@US-ADM-32
Feature: Notify an author about a moderation withdrawal
  In order that students know which test was withdrawn and why
  As an administrator
  I want the author to be notified when I withdraw their custom test, without knowing who reported it

  Background:
    Given There is a registered user with username "snitch" and password "password" and email "snitch@sample.app"
    And There is a registered user with username "author" and password "password" and email "author@sample.app"
    And "author" has a published custom test "Moderated quiz" with a question "Moderated question?"

  Scenario: A withdrawal needs a reason and the notification never reveals the reporter
    Given I login as "snitch" with password "password"
    And I report the test "Moderated quiz" with reason "INAPPROPRIATE" and description "Offensive wording"
    And I login as "admin" with password "password"
    When the administrator withdraws the test "Moderated quiz" without a reason
    Then The response code is 400
    And The error message is "A moderation reason is required"
    When the administrator withdraws the test "Moderated quiz" with reason "Inappropriate content"
    Then The response code is 200
    When I login as "author" with password "password"
    And I open my notifications
    Then my notifications have one about "Moderated quiz" with reason "Inappropriate content" and today's date
    And my notifications never mention "snitch"

  Scenario: No notification is sent to a suspended author, but the reason is stored with the test
    Given The account "author" is suspended
    And I login as "admin" with password "password"
    When the administrator withdraws the test "Moderated quiz" with reason "Inappropriate content"
    Then The response code is 200
    And "author" has no notifications
    And the test "Moderated quiz" is withdrawn with the stored reason "Inappropriate content"
