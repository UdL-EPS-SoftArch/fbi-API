@US-EST-47
Feature: View my notifications

  Background:
    Given There is a registered user with username "reader" and password "password" and email "reader@sample.app"

  Scenario Outline: My inbox shows only my notifications, newest first
    Given the following inbox notifications
      | recipient | message | age in days | seen  |
      | <owner>   | First   | 1           | false |
      | <owner>   | Older   | 2           | true  |
      | <other>   | Private | 0           | false |
      | <owner>   | Second  | 1           | false |
    And I login as "<owner>" with password "password"
    When I open my notification list
    Then my notification messages in order are "Second, First, Older"
    And my unread notification total is 2 with a page size of 1
    Examples:
      | owner  | other  |
      | reader | admin  |
      | admin  | reader |

  Scenario: A new notification links to the related content
    Given the administrator sends "Badge earned" to "reader" linking to "/badges/42"
    And I login as "reader" with password "password"
    When I open my notification list
    Then my notification messages in order are "Badge earned"
    And the first notification links to "/badges/42"

  Scenario: Marking a notification as read twice only reduces the counter once
    Given the following inbox notifications
      | recipient | message | age in days | seen  |
      | reader    | Award   | 1           | false |
      | reader    | Change  | 2           | false |
    And I login as "reader" with password "password"
    When I mark notification "Award" as read
    Then notification "Award" is stored as read
    And my unread notification total is 1 with a page size of 1
    When I mark notification "Award" as read
    Then my unread notification total is 1 with a page size of 1
    When I mark notification "Change" as read
    Then my unread notification total is 0 with a page size of 1

  Scenario: A student cannot mark another recipient's notification as read
    Given the following inbox notifications
      | recipient | message | age in days | seen  |
      | admin     | Private | 1           | false |
    And I login as "reader" with password "password"
    When I try to mark notification "Private" as read
    Then The response code is 404
    And notification "Private" is stored as unread

  Scenario Outline: Personal notifications require authentication
    Given I'm not logged in
    When I request the notification search "<search>"
    Then The response code is 401
    Examples:
      | search         |
      | findMine       |
      | findUnseenMine |

  Scenario: Automatic cleanup deletes only notifications older than 90 days
    Given the following inbox notifications
      | recipient | message  | age in days | seen  |
      | reader    | Expired  | 91          | false |
      | admin     | Old read | 91          | true  |
      | reader    | Boundary | 90          | false |
      | admin     | Recent   | 89          | true  |
    When the scheduled notification cleanup runs
    Then the remaining inbox notifications are "Boundary, Recent"
