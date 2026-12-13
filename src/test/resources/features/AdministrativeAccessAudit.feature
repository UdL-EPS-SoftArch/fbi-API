@US-ADM-02 @US-ADM-35
Feature: Audit denied administrative access
  Scenario Outline: Denied administrative requests are recorded
    Given <actor>
    When I create a subject through the API
    Then The response code is <status>
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST /subjects" by "<identity>"

    Examples:
      | actor                                     | status | identity  |
      | I login as "demo" with password "password" | 403    | demo      |
      | I'm not logged in                         | 401    | anonymous |

  Scenario: Denying an official test creation on a shared route is audited
    Given There is a subject named "Audit denied creation"
    And I login as "demo" with password "password"
    When I submit the official test "Audit rejected draft" in subject "Audit denied creation" for year "2025"
    Then The response code is 403
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST /tests" by "demo"

  Scenario: A denied write to an official test is audited before its visibility is resolved
    Given There is a subject named "Audit denied change"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Audit private official draft" in subject "Audit denied change"
    And the audit target is test "Audit private official draft"
    And I login as "demo" with password "password"
    When I send audit operation "PATCH" to "{target}" with body '{"title":"Rejected change"}'
    Then The response code is 403
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "PATCH {target}" by "demo"
