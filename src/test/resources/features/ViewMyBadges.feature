@US-EST-27
Feature: View my badges
  In order to track my achievements
  As a student
  I want to see the badges I have earned with their icon and the date I earned them

  Background:
    Given There is a registered user with username "badge-viewer-ana" and password "password" and email "badge-viewer-ana@sample.app"
    And There is a registered user with username "badge-viewer-bea" and password "password" and email "badge-viewer-bea@sample.app"
    And "badge-viewer-ana" earned the badge "Viewer first steps" with icon "/icons/first-steps.png" on "2026-12-01"
    And "badge-viewer-ana" earned the badge "Viewer perfect score" with icon "/icons/perfect.png" on "2026-12-10"

  Scenario: My badges show the name, icon and date earned, newest first
    Given I login as "badge-viewer-ana" with password "password"
    When I open my badges
    Then The response code is 200
    And my badges in order are
      | badge                | icon                   | earned on  | active |
      | Viewer perfect score | /icons/perfect.png     | 2026-12-10 | true   |
      | Viewer first steps   | /icons/first-steps.png | 2026-12-01 | true   |

  Scenario: Without badges my list is empty and the requirements are available
    Given I login as "badge-viewer-bea" with password "password"
    When I open my badges
    Then my badges list is empty
    When I open the badge requirements
    Then The response code is 200

  Scenario: A deactivated badge stays in the list of the student who earned it
    Given the badge "Viewer first steps" is deactivated
    And I login as "badge-viewer-ana" with password "password"
    When I open my badges
    Then my badges in order are
      | badge                | icon                   | earned on  | active |
      | Viewer perfect score | /icons/perfect.png     | 2026-12-10 | true   |
      | Viewer first steps   | /icons/first-steps.png | 2026-12-01 | false  |

  Scenario: A visitor cannot list badges as their own
    Given I'm not logged in
    When I open my badges
    Then The response code is 401
