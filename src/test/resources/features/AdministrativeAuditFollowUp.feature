@US-ADM-35 @audit-follow-up
Feature: Audit additional administrative operations

  Scenario Outline: An anonymous request to a shared official-test operation is audited
    Given I login as "admin" with password "password"
    And There is a subject named "Audit shared test subject"
    And I have a draft "OFFICIAL" test "Audit guarded official draft" in subject "Audit shared test subject"
    And the audit target is <target>
    And I'm not logged in
    When I send audit operation "POST" to "<path>" with body '<body>'
    Then The response code is 401
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST <path>" by "anonymous"

    Examples:
      | target                              | path               | body                                                                             |
      | subject "Audit shared test subject" | /tests             | {"title":"Official draft","subject":"{target}","testType":"OFFICIAL","year":2025} |
      | test "Audit guarded official draft" | /test-previews     | {"test":"{target}","answers":[]}                                                  |
      | test "Audit guarded official draft" | /question-reorders | {"test":"{target}","questionIds":[]}                                              |
      | test "Audit guarded official draft" | /questions         | {"test":"{target}","questionText":"Unpublished official question","score":1}      |

  Scenario: An anonymous change to the answer options of an official question is audited
    Given I login as "admin" with password "password"
    And There is a subject named "Audit shared option subject"
    And I have a draft "OFFICIAL" test "Audit guarded options draft" in subject "Audit shared option subject"
    And I add a question to test "Audit guarded options draft" worth 1 points with 2 options, 1 of them correct
    And the audit target is the first question of test "Audit guarded options draft"
    And I'm not logged in
    When I send audit operation "POST" to "/answerOptions" with body '{"question":"{target}","optionText":"New option"}'
    Then The response code is 401
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST /answerOptions" by "anonymous"

  Scenario: An anonymous request to create a custom draft is denied without an administrative audit entry
    Given There is a subject named "Audit custom test subject"
    And the audit target is subject "Audit custom test subject"
    And I'm not logged in
    When I send audit operation "POST" to "/tests" with body '{"title":"Custom draft","subject":"{target}","testType":"CUSTOM"}'
    Then The response code is 401
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log contains no denied attempt to "POST /tests"

  Scenario: A student's attempt to moderate another student's test is audited
    Given There is a subject named "Audit moderation denial subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Audit moderation denial test" in subject "Audit moderation denial subject"
    And the audit target is test "Audit moderation denial test" already in status "PUBLISHED"
    And There is a registered user with username "audit-student" and password "password" and email "audit-student@example.test"
    And I login as "audit-student" with password "password"
    When I send audit operation "PATCH" to "{target}" with body '{"status":"WITHDRAWN","moderationReason":"Reported content"}'
    Then The response code is 403
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "PATCH {target}" by "audit-student"

  Scenario: Editing a subject records the actual change only once
    Given I login as "admin" with password "password"
    And There is a subject named "Audited subject"
    And the audit target is subject "Audited subject"
    When I send audit operation "PATCH" to "{target}" with body '{"description":"Updated description"}'
    Then The response code is 200
    When I send audit operation "PATCH" to "{target}" with body '{"description":"Updated description"}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "SUBJECT_UPDATED" by "admin" for that target

  Scenario: A rejected subject edit produces no successful audit entry
    Given I login as "admin" with password "password"
    And There is a subject named "Audit invalid subject"
    And the audit target is subject "Audit invalid subject"
    When I send audit operation "PATCH" to "{target}" with body '{"name":""}'
    Then The response code is 400
    When I read the audit log
    Then the audit log has no "SUBJECT_UPDATED" entry for that target

  Scenario Outline: An official test change leaves an audit entry
    Given I login as "admin" with password "password"
    And There is a subject named "Audit official changes subject"
    And I have a draft "OFFICIAL" test "Audit official changes draft" in subject "Audit official changes subject"
    And the audit target is test "Audit official changes draft"
    When I send audit operation "<method>" to "{target}<query>" with body '<body>'
    Then The response code is <status>
    When I read the audit log
    Then the audit log records "<action>" by "admin" for that target

    Examples:
      | method | status | action       | query           | body                            |
      | PATCH  | 200    | TEST_UPDATED |                 | {"title":"Updated audit draft"} |
      | DELETE | 204    | TEST_DELETED | ?confirmed=true |                                 |

  Scenario: Adding a question to an official test is audited against the test
    Given I login as "admin" with password "password"
    And There is a subject named "Audit official question subject"
    And I have a draft "OFFICIAL" test "Audit official question draft" in subject "Audit official question subject"
    And the audit target is test "Audit official question draft"
    When I send audit operation "POST" to "/questions" with body '{"test":"{target}","questionText":"New official question","score":1}'
    Then The response code is 201
    When I read the audit log
    Then the audit log records "TEST_UPDATED" by "admin" for that target
    And that audit entry has reason "Question added"

  Scenario: A published official test cannot bypass the audited withdrawal
    Given I login as "admin" with password "password"
    And There is a subject named "Audit withdrawal guard subject"
    And I have a draft "OFFICIAL" test "Audit withdrawal guard test" in subject "Audit withdrawal guard subject"
    And the audit target is test "Audit withdrawal guard test" already in status "PUBLISHED"
    When I send audit operation "PATCH" to "{target}" with body '{"status":"DRAFT"}'
    Then The response code is 409
    When I send audit operation "PATCH" to "{target}?confirmed=true" with body '{"status":"WITHDRAWN"}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "TEST_WITHDRAWN" by "admin" for that target
    And the audit log records "RANKINGS_RECALCULATED" by "admin" for that target

  Scenario: Closing a report is final and keeps a single audit entry
    Given I login as "admin" with password "password"
    And a pending report is the audit target
    And I send audit operation "PATCH" to "{target}" with body '{"status":"IN_REVIEW"}'
    When I send audit operation "PATCH" to "{target}" with body '{"status":"RESOLVED","resolutionComment":"Audited closure"}'
    Then The response code is 200
    When I send audit operation "PATCH" to "{target}" with body '{"status":"PENDING"}'
    Then The response code is 409
    When I send audit operation "PATCH" to "{target}" with body '{"status":"DISMISSED"}'
    Then The response code is 409
    When I send audit operation "PATCH" to "{target}" with body '{"status":"RESOLVED"}'
    Then The response code is 200
    When I read the audit log
    Then the audit log records "REPORT_CLOSED" by "admin" for that target
