@US-ADM-34
Feature: Assign or revoke the administrator role

  Background:
    Given There is a registered user with username "role-target" and password "password" and email "role-target@sample.app"

  Scenario Outline: An existing session reflects a confirmed administrator role change
    Given "role-target" starts with the "<before>" role for a role-change test
    And "role-target" has an existing Bearer session for a role-change test
    When the role-change session requests the audit log
    Then The response code is <initialAccess>
    Given I login as "admin" with password "password"
    When I request the "<after>" role for "role-target" with confirmation "true"
    Then The response code is 201
    When the role-change session requests its identity
    Then The response code is 200
    And I am logged in as "role-target" with role "<after>"
    When the role-change session requests the audit log
    Then The response code is <newAccess>
    When I read the audit log
    Then the role-change audit records "<action>" by "admin" for "role-target"

    Examples:
      | before  | after   | initialAccess | newAccess | action             |
      | STUDENT | ADMIN   | 403           | 200       | ADMIN_ROLE_GRANTED |
      | ADMIN   | STUDENT | 200           | 403       | ADMIN_ROLE_REVOKED |

  Scenario Outline: Only an administrator can grant the administrator role
    Given <actor>
    When I request the "ADMIN" role for "role-target" with confirmation "true"
    Then The response code is <status>
    And The user "role-target" has the "STUDENT" role
    Given I login as "admin" with password "password"
    When I read the audit log
    Then there is no successful role-change audit for "role-target"

    Examples:
      | actor                                            | status |
      | I'm not logged in                                | 401    |
      | I login as "demo" with password "password"        | 403    |
      | I login as "role-target" with password "password" | 403    |

  Scenario Outline: A role change requires explicit confirmation
    Given I login as "admin" with password "password"
    When I request the "ADMIN" role for "role-target" with confirmation "<confirmation>"
    Then The response code is 400
    And The user "role-target" has the "STUDENT" role
    When I read the audit log
    Then there is no successful role-change audit for "role-target"

    Examples:
      | confirmation |
      |              |
      | false        |

  Scenario Outline: An administrator cannot revoke their own role
    Given "role-target" starts with the "<otherRole>" role for a role-change test
    And I login as "admin" with password "password"
    When I request the "STUDENT" role for "admin" with confirmation "true"
    Then The response code is 403
    And The user "admin" has the "ADMIN" role
    And The user "role-target" has the "<otherRole>" role
    When I read the audit log
    Then there is no successful role-change audit for "admin"

    Examples:
      | otherRole |
      | STUDENT   |
      | ADMIN     |

  Scenario: Concurrent revocations cannot leave the system without an administrator
    Given "role-target" starts with the "ADMIN" role for a role-change test
    When "admin" and "role-target" concurrently request revocation of each other's role
    Then one revocation succeeds and one administrator remains
    When the remaining administrator requests the audit log
    Then the role-change audit records only the successful revocation
