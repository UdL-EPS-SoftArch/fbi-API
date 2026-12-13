@US-ADM-02
Feature: Restrict administrative access
  Protect administrative operations when clients call the API directly.

  Scenario Outline: Only administrators can <operation>
    Given the administrative access fixture "<fixture>"
    When a visitor, a student and an administrator each send "<method>" to "<path>" with body '<body>'
    Then the visitor receives 401, the student receives 403 and the administrator receives <success>

    Examples:
      | operation                               | fixture                          | method | path                    | success | body |
      | create a subject                        | none                             | POST   | /subjects               | 201     | {"name":"US-ADM-02 new subject"} |
      | edit a subject                          | subject                          | PATCH  | {item}                  | 200     | {"description":"Updated subject"} |
      | replace a subject                       | subject                          | PUT    | {item}                  | 200     | {"name":"US-ADM-02 replacement subject","description":"Updated subject"} |
      | delete a subject                        | subject                          | DELETE | {item}?confirmed=true&confirmation=US-ADM-02 existing subject | 204 | |
      | create a badge                          | none                             | POST   | /badges                 | 201     | {"name":"US-ADM-02 new badge","requirementType":"OFFICIAL_TESTS_COMPLETED","requirementValue":1} |
      | edit a badge                            | badge                            | PATCH  | {item}                  | 200     | {"description":"Updated badge"} |
      | replace a badge                         | badge                            | PUT    | {item}                  | 200     | {"name":"US-ADM-02 replacement badge","requirementType":"OFFICIAL_TESTS_COMPLETED","requirementValue":1} |
      | delete a badge                          | badge                            | DELETE | {item}                  | 204     | |
      | edit a leaderboard entry                | leaderboard entry                | PATCH  | {item}                  | 200     | {"score":20} |
      | replace a leaderboard entry             | leaderboard entry                | PUT    | {item}                  | 200     | {"leaderboardType":"SUBJECT","score":20,"rank":1} |
      | delete a leaderboard entry              | leaderboard entry                | DELETE | {item}                  | 204     | |
      | send a notification                     | none                             | POST   | /notifications          | 201     | {"recipient":"{student}","message":"US-ADM-02 administrative notification"} |
      | dismiss a report                        | student's report                 | PATCH  | {item}                  | 200     | {"status":"DISMISSED","resolutionComment":"US-ADM-02 dismissed"} |
      | replace and dismiss a report            | student's report                 | PUT    | {item}                  | 200     | {"reporter":"{student}","reason":"US-ADM-02 pending report","status":"DISMISSED","resolutionComment":"US-ADM-02 dismissed"} |
      | delete a report                         | student's report                 | DELETE | {item}                  | 204     | |
      | dismiss another user's report           | another user's report            | PATCH  | {item}                  | 200     | {"status":"DISMISSED","resolutionComment":"US-ADM-02 dismissed"} |
      | remove an awarded badge                 | student's awarded badge          | DELETE | {item}                  | 204     | |
      | create an official draft                | subject                          | POST   | /tests                  | 201     | {"title":"US-ADM-02 new official draft","subject":"{item}","testType":"OFFICIAL","year":2025} |
      | edit a private official draft           | official draft                   | PATCH  | {item}                  | 200     | {"title":"US-ADM-02 edited official draft"} |
      | delete a former admin's official draft  | former admin's draft             | DELETE | {item}?confirmed=true  | 204     | |
      | validate an official draft              | official draft                   | POST   | /test-validations       | 201     | {"test":"{item}"} |
      | check an official draft for publication | former admin's draft             | GET    | {item}/publicationCheck | 200     | |
      | grade a preview of an official draft    | former admin's draft             | POST   | /test-previews          | 201     | {"test":"{item}","answers":[]} |
      | edit another user's official question   | another user's official question | PATCH  | {item}                  | 200     | {"questionText":"Edited question"} |
      | add an option to an official question   | official question                | POST   | /answerOptions          | 201     | {"question":"{item}","optionText":"New option"} |
      | edit an official answer option          | official answer option           | PATCH  | {item}                  | 200     | {"optionText":"Edited option"} |
      | delete an official answer option        | official answer option           | DELETE | {item}                  | 204     | |

  Scenario: An existing session loses administrative access on the next request
    Given I have a Bearer session for a test administrator
    When I use that session to create the subject "US-ADM-02 before revocation"
    Then The response code is 201
    Given the role of that administrator has been revoked
    When I use that session to create the subject "US-ADM-02 after revocation"
    Then The response code is 403
    And the subject "US-ADM-02 after revocation" does not exist

  Scenario: A former administrator can no longer read the answer key of their official test
    Given the administrative access fixture "official answer option"
    When the student and the administrator each request the official answer key
    Then only the administrator can see which option is correct

  Scenario: A student can still edit and preview their custom draft
    Given There is a subject named "US-ADM-02 custom test subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "US-ADM-02 custom draft" in subject "US-ADM-02 custom test subject"
    When I change the title of test "US-ADM-02 custom draft" to "US-ADM-02 edited custom draft"
    Then The response code is 200
    Given I add a question to test "US-ADM-02 edited custom draft" worth 1 points with 2 options, 1 of them correct
    And I add a question to test "US-ADM-02 edited custom draft" worth 2 points with 2 options, 1 of them correct
    When I submit a grading preview of "US-ADM-02 edited custom draft"
    Then The response code is 201
