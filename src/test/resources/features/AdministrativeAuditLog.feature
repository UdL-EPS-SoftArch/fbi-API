@US-ADM-35
Feature: View the administrative audit log

  Background:
    Given I login as "admin" with password "password"

  Scenario: Publishing an official test is audited
    Given There is a subject named "Audit subject"
    And I have a draft "OFFICIAL" test "Audit official draft" in subject "Audit subject"
    And I add 5 valid questions worth 1 points each to test "Audit official draft"
    And I mark test "Audit official draft" as validated
    And the audit target is test "Audit official draft"
    When I publish the test "Audit official draft" with public visibility "true"
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_PUBLISHED" by "admin" for that target

  Scenario Outline: An official test transition audits the change and recalculation
    Given There is a subject named "Audit subject"
    And I have a draft "OFFICIAL" test "Audit official test" in subject "Audit subject"
    And I add 5 valid questions worth 1 points each to test "Audit official test"
    And the audit target is test "Audit official test" already in status "<start>"
    When I send audit operation "PATCH" to "{target}<confirmation>" with body '{"status":"<end>","isPublic":true}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "<action>" by "admin" for that target
    And the audit log records "RANKINGS_RECALCULATED" by "admin" for that target

    Examples:
      | start     | end       | action         | confirmation    |
      | PUBLISHED | WITHDRAWN | TEST_WITHDRAWN | ?confirmed=true |
      | WITHDRAWN | PUBLISHED | TEST_PUBLISHED |                 |

  Scenario: A moderation withdrawal preserves the administrator's reason
    Given There is a subject named "Audit subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Audit moderated test" in subject "Audit subject"
    And the audit target is test "Audit moderated test" already in status "PUBLISHED"
    And I login as "admin" with password "password"
    When I send audit operation "PATCH" to "{target}?confirmed=true" with body '{"status":"WITHDRAWN","moderationReason":"Contains copied exam material"}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_MODERATION_WITHDRAWN" by "admin" for that target
    And that audit entry has reason "Contains copied exam material"

  Scenario Outline: Changes to a badge are audited
    Given a badge is the audit target
    When I send audit operation "<method>" to "<path>" with body '<body>'
    Then The response code is <status>
    When I read the audit log
    Then the audit log records "<action>" by "admin" for that target

    Examples:
      | method | path     | status | action        | body |
      | POST   | /badges  | 201    | BADGE_CREATED | {"name":"Audit created badge","requirementType":"OFFICIAL_TESTS_COMPLETED","requirementValue":1} |
      | PATCH  | {target} | 200    | BADGE_UPDATED | {"isActive":false} |
      | DELETE | {target} | 204    | BADGE_DELETED | |

  Scenario Outline: Closing a report is audited
    Given a pending report is the audit target
    And I send audit operation "PATCH" to "{target}" with body '{"status":"IN_REVIEW"}'
    When I send audit operation "PATCH" to "{target}" with body '{"status":"<status>","resolutionComment":"Audited closure"}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "REPORT_CLOSED" by "admin" for that target

    Examples:
      | status    |
      | RESOLVED  |
      | DISMISSED |

  Scenario: An invalid publication does not create a success entry
    Given There is a subject named "Audit subject"
    And I have a draft "OFFICIAL" test "Audit invalid publication" in subject "Audit subject"
    And the audit target is test "Audit invalid publication"
    When I publish the test "Audit invalid publication" with public visibility "true"
    Then The response code is 400
    When I read the audit log
    Then the audit log has no "TEST_PUBLISHED" entry for that target
    And the audit log has no "RANKINGS_RECALCULATED" entry for that target

  Scenario Outline: Audit entries can be filtered by actor, action and date
    Given There is a registered user with username "audit-reviewer" and password "password" and email "audit-reviewer@sample.app"
    And The account "audit-reviewer" is an administrator
    And administrators have recorded badge changes at distinct times
    When I filter the audit log by actor "<actor>", action "<action>", from "<from>" and to "<to>"
    Then the audit results contain exactly "<entries>"

    Examples:
      | actor          | action        | from                 | to                   | entries                           |
      | audit-reviewer |               |                      |                      | reviewer:BADGE_CREATED            |
      |                | BADGE_UPDATED |                      |                      | middle:BADGE_UPDATED              |
      |                |               | 2026-01-01T00:01:00Z | 2026-01-01T00:02:00Z | middle:BADGE_CREATED,middle:BADGE_UPDATED,reviewer:BADGE_CREATED |
      | admin          | BADGE_CREATED | 2026-01-01T00:01:00Z | 2026-01-01T00:02:00Z | middle:BADGE_CREATED              |

  Scenario: The audit collection is paginated
    Given There is a registered user with username "audit-reviewer" and password "password" and email "audit-reviewer@sample.app"
    And The account "audit-reviewer" is an administrator
    And administrators have recorded badge changes at distinct times
    When I read the first audit page with size 1
    Then the audit page contains 1 entry and reports 5 total entries

  Scenario Outline: Only administrators can consult the audit log
    Given <actor>
    When I request the audit path "<path>"
    Then The response code is <status>

    Examples:
      | actor                                      | path                                 | status |
      | I'm not logged in                          | /auditEntries                        | 401    |
      | I'm not logged in                          | /auditEntries/search/filter          | 401    |
      | I login as "demo" with password "password"  | /auditEntries                        | 403    |
      | I login as "demo" with password "password"  | /auditEntries/search/filter          | 403    |

  Scenario Outline: An administrator cannot modify the audit log over HTTP
    Given I created an audited badge and read its audit entry
    When I try to modify the audit log with "<method>"
    Then The response code is 405
    When I read the audit log
    Then the audit log retains the original entry without forged entries

    Examples:
      | method |
      | POST   |
      | PUT    |
      | PATCH  |
      | DELETE |
