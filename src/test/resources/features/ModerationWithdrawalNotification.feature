@US-EST-34
Feature: Be notified when my custom test is withdrawn by moderation
  In order to know that my test has been taken down and why
  As a student
  I want to receive a notification when an administrator withdraws one of my custom tests

  # "Withdrawn (moderation)" with its reason in My tests is covered by MyTestStatus.feature, and the
  # history of the attempts by WithdrawnTestResults.feature
  Scenario: The author receives an in-app notification and an email with the title, reason and date
    Given There is a subject named "My tests SQL"
    And I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title         | owner  | type   | status    | public |
      | Reported quiz | author | CUSTOM | PUBLISHED | true   |
    And I login as "admin" with password "password"
    When the administrator withdraws the test "Reported quiz" with reason "Inappropriate content"
    Then The response code is 200
    When I sign back in as the custom test author
    And I open my notifications
    Then The response code is 200
    And my notifications have one about "Reported quiz" with reason "Inappropriate content" and today's date
    And the author of "Reported quiz" received an email with the same title, reason and date

  Scenario: Nothing is sent when the author's account no longer exists
    Given There is a subject named "Orphan subject"
    And a published custom test "Orphan quiz" whose author account no longer exists
    And I login as "admin" with password "password"
    When the administrator withdraws the test "Orphan quiz" with reason "Inappropriate content"
    Then The response code is 200
    And no notification or email was created for "Orphan quiz"
