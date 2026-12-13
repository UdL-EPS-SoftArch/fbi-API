@US-ADM-02 @private-official-access
Feature: Authorize shared commands before resolving private official references

  Scenario Outline: An operation on a private official draft requires an administrator
    Given I login as "admin" with password "password"
    And There is a subject named "Private official test subject"
    And I have a draft "OFFICIAL" test "Private official draft" in subject "Private official test subject"
    And I add a question to test "Private official draft" worth 1 points with 2 options, 1 of them correct
    And the audit target is <target>
    And I'm not logged in
    When I send audit operation "POST" to "<path>" with body '<body>'
    Then The response code is 401
    Given I login as "demo" with password "password"
    When I send audit operation "POST" to "<path>" with body '<body>'
    Then The response code is 403
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST <path>" by "demo"
    And the audit log records a denied attempt to "POST <path>" by "anonymous"
    When I send audit operation "POST" to "<path>" with body '<body>'
    Then The response code is 201

    Examples:
      | target                                              | path           | body                                                                       |
      | test "Private official draft"                       | /questions     | {"test":"{target}","questionText":"Additional official question","score":1} |
      | the first question of test "Private official draft" | /answerOptions | {"question":"{target}","optionText":"Additional official option"}           |
      | test "Private official draft"                       | /test-previews | {"test":"{target}","answers":[]}                                            |

  Scenario: Reordering a private official draft requires an administrator
    Given I login as "admin" with password "password"
    And There is a subject named "Private official reorder subject"
    And I have a draft "OFFICIAL" test "Private official reorder draft" in subject "Private official reorder subject"
    And the audit target is test "Private official reorder draft"
    And I'm not logged in
    When I send audit operation "POST" to "/question-reorders" with body '{"test":"{target}","questionIds":[]}'
    Then The response code is 401
    Given I login as "demo" with password "password"
    When I send audit operation "POST" to "/question-reorders" with body '{"test":"{target}","questionIds":[]}'
    Then The response code is 403
    Given I login as "admin" with password "password"
    When I read the audit log
    Then the audit log records a denied attempt to "POST /question-reorders" by "demo"
    And the audit log records a denied attempt to "POST /question-reorders" by "anonymous"
    When I send audit operation "POST" to "/question-reorders" with body '{"test":"{target}","questionIds":[]}'
    Then The response code is 201

  Scenario: A student can use the same commands on their custom draft
    Given There is a subject named "Own custom test subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Own custom draft" in subject "Own custom test subject"
    And the audit target is test "Own custom draft"
    When I send audit operation "POST" to "/question-reorders" with body '{"test":"{target}","questionIds":[]}'
    Then The response code is 201
    When I send audit operation "POST" to "/questions" with body '{"test":"{target}","questionText":"Custom question","score":1}'
    Then The response code is 201
    When I send audit operation "POST" to "/test-previews" with body '{"test":"{target}","answers":[]}'
    Then The response code is 201
    Given the audit target is the first question of test "Own custom draft"
    When I send audit operation "POST" to "/answerOptions" with body '{"question":"{target}","optionText":"Custom option"}'
    Then The response code is 201
