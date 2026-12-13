@US-ADM-33
Feature: Suspend and reactivate student accounts

  Background:
    Given There is a registered user with username "moderated-student" and password "password" and email "moderated-student@sample.app"

  Scenario: Suspending a student blocks login and records the reason
    Given I have a session as "moderated-student" with password "password"
    And I login as "admin" with password "password"
    When I request account suspension for "moderated-student" with reason "Repeated rule violations" and confirmation "true"
    Then The response code is 201
    And the account "moderated-student" remains suspended
    And a suspension email with reason "Repeated rule violations" is sent to "moderated-student@sample.app"
    When I request my identity with my session
    Then The response code is 401
    And The error code is "SESSION_EXPIRED"
    When I start a session with "moderated-student" and password "password"
    Then The response code is 403
    And The error code is "ACCOUNT_SUSPENDED"
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the suspension audit records "ACCOUNT_SUSPENDED" by "admin" for "moderated-student" with reason "Repeated rule violations"

  Scenario Outline: A suspended student's profile and custom test are hidden
    Given "moderated-student" has a public profile and a published public custom test
    And The account "moderated-student" is suspended
    And <viewer>
    When I look up the student's profile and custom test
    Then the student's profile and custom test are hidden

    Examples:
      | viewer                                    |
      | I'm not logged in                         |
      | I login as "demo" with password "password" |

  Scenario: Reactivation restores visibility and requires a new session
    Given "moderated-student" has a public profile and a published public custom test
    And I'm not logged in
    When I look up the student's profile and custom test
    Then the student's profile and custom test are visible
    Given I have a session as "moderated-student" with password "password"
    And I login as "admin" with password "password"
    When I request account suspension for "moderated-student" with reason "Repeated rule violations" and confirmation "true"
    Then The response code is 201
    Given I login as "demo" with password "password"
    When I look up the student's profile and custom test
    Then the student's profile and custom test are hidden
    Given I login as "admin" with password "password"
    When I request account reactivation for "moderated-student" with confirmation "true"
    Then The response code is 201
    And the account "moderated-student" remains active
    When I read the audit log
    Then the suspension audit records "ACCOUNT_REACTIVATED" by "admin" for "moderated-student"
    Given I'm not logged in
    When I look up the student's profile and custom test
    Then the student's profile and custom test are visible
    When I request my identity with my session
    Then The response code is 401
    And The error code is "SESSION_EXPIRED"
    Given I have a session as "moderated-student" with password "password"
    When I request my identity with my session
    Then The response code is 200
    And I am logged in as "moderated-student" with role "STUDENT"

  Scenario: Direct links cannot reveal a suspended author's test questions or answers
    Given "moderated-student" has a public profile and a published public custom test
    And the public custom test has a question and answer option
    And I login as "demo" with password "password"
    When I follow the links to the custom test question and answer option
    Then both content links return 200
    Given The account "moderated-student" is suspended
    When I follow the links to the custom test question and answer option
    Then both content links return 404

  Scenario: A suspended student must be reactivated before being promoted
    Given The account "moderated-student" is suspended
    And I login as "admin" with password "password"
    When I request the "ADMIN" role for "moderated-student" with confirmation "true"
    Then The response code is 409
    And The user "moderated-student" has the "STUDENT" role
    And the account "moderated-student" remains suspended

  Scenario: Profile editing cannot bypass the suspension command
    Given I login as "admin" with password "password"
    When I try to suspend "moderated-student" through a profile update
    Then The response code is 400
    And the account "moderated-student" remains active

  Scenario Outline: Only an administrator can change a student's suspension status
    Given the account "moderated-student" starts <state>
    And <actor>
    When I request account <operation> for "moderated-student" with reason "Repeated rule violations" and confirmation "true"
    Then The response code is <status>
    And the account "moderated-student" remains <state>
    Given I login as "admin" with password "password"
    When I read the audit log
    Then there is no successful suspension change in the audit log for "moderated-student"

    Examples:
      | state     | actor                                      | operation    | status |
      | active    | I'm not logged in                          | suspension   | 401    |
      | active    | I login as "demo" with password "password"  | suspension   | 403    |
      | suspended | I'm not logged in                          | reactivation | 401    |
      | suspended | I login as "demo" with password "password"  | reactivation | 403    |

  Scenario Outline: An administrator cannot suspend an administrator account
    Given The account "moderated-student" is an administrator
    And I login as "admin" with password "password"
    When I request account suspension for "<target>" with reason "Repeated rule violations" and confirmation "true"
    Then The response code is 403
    And the account "<target>" remains active
    When I read the audit log
    Then there is no successful suspension change in the audit log for "<target>"

    Examples:
      | target            |
      | admin             |
      | moderated-student |

  Scenario Outline: Suspension requires a reason and explicit confirmation
    Given I login as "admin" with password "password"
    When I request account suspension for "moderated-student" with reason <reason> and confirmation "<confirmed>"
    Then The response code is 400
    And the account "moderated-student" remains active
    When I read the audit log
    Then there is no successful suspension change in the audit log for "moderated-student"

    Examples:
      | reason                     | confirmed |
      | ""                         | true      |
      | "   "                      | true      |
      | "Repeated rule violations" |           |
      | "Repeated rule violations" | false     |

  Scenario Outline: Reactivation requires explicit confirmation
    Given The account "moderated-student" is suspended
    And I login as "admin" with password "password"
    When I request account reactivation for "moderated-student" with confirmation "<confirmed>"
    Then The response code is 400
    And the account "moderated-student" remains suspended
    When I read the audit log
    Then there is no successful suspension change in the audit log for "moderated-student"

    Examples:
      | confirmed |
      |           |
      | false     |
