@us-adm-16
Feature: Validate an official test before publication
  Administrators can review an official draft and record its validation.

  Background:
    Given There is a subject named "Official test review"
    And There is a registered user with username "officialReviewer" and password "password" and email "officialReviewer@sample.app"
    And The account "officialReviewer" is an administrator
    And I login as "admin" with password "password"

  Scenario: Another administrator previews and checks the grading of an official draft
    Given I have a draft "OFFICIAL" test "Official review preview" in subject "Official test review"
    And I add a question to test "Official review preview" worth 2 points with 2 options, 1 of them correct
    And I add a question to test "Official review preview" worth 3 points with 2 options, 1 of them correct
    And I add a question to test "Official review preview" worth 5 points with 2 options, 1 of them correct
    And I login as "officialReviewer" with password "password"
    When I open the test for validation "Official review preview"
    Then The response code is 200
    And The answer key for "Official review preview" shows scores 2, 3 and 5 and maximum 10
    Given I remember the global and subject rankings before the review preview
    When I submit a grading preview of "Official review preview"
    Then The response code is 201
    And The preview score is 2 and no attempt or answer was saved
    And The global and subject rankings are unchanged by the review preview

  Scenario Outline: An administrator records their validation of an official draft
    Given I have a draft "OFFICIAL" test "<test>" in subject "Official test review"
    And I add 5 valid questions worth 1 points each to test "<test>"
    And I login as "<reviewer>" with password "password"
    When I mark test "<test>" as validated
    Then The response code is 201
    And The official draft "<test>" records validation by "<reviewer>" at the time of the request

    Examples:
      | test                     | reviewer         |
      | Official review by peer  | officialReviewer |
      | Official review by owner | admin            |

  Scenario: Editing a test cannot assign a validator or a validation date
    Given I have a draft "OFFICIAL" test "Official review metadata" in subject "Official test review"
    And I login as "officialReviewer" with password "password"
    When I mark test "Official review metadata" as validated
    Then The response code is 201
    Given I login as "admin" with password "password"
    When I send different validation metadata in an update to "Official review metadata"
    Then The response code is 200
    And The official draft "Official review metadata" records validation by "officialReviewer" at the time of the request

  Scenario Outline: Editing reviewed content clears the recorded validation
    Given I have a draft "OFFICIAL" test "<test>" in subject "Official test review"
    And I add 5 valid questions worth 1 points each to test "<test>"
    And I login as "officialReviewer" with password "password"
    When I mark test "<test>" as validated
    Then The response code is 201
    And The official draft "<test>" records validation by "officialReviewer" at the time of the request
    Given I login as "admin" with password "password"
    When I edit the "<field>" of the reviewed test "<test>"
    Then The review content edit is saved
    And The reviewed test no longer has a recorded validation

    Examples:
      | test                          | field        |
      | Official review edit title    | title        |
      | Official review edit question | questionText |
      | Official review edit option   | optionText   |

  Scenario Outline: Only authenticated administrators can validate an official draft
    Given I have a draft "OFFICIAL" test "<test>" in subject "Official test review"
    And <actor>
    When I mark test "<test>" as validated
    Then The response code is <status>

    Examples:
      | test                             | actor                                      | status |
      | Official review denied student   | I login as "demo" with password "password" | 403    |
      | Official review denied anonymous | I'm not logged in                          | 401    |

  Scenario: A custom draft cannot be marked as validated by an administrator
    Given I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Custom review rejected" in subject "Official test review"
    And I login as "officialReviewer" with password "password"
    When I mark test "Custom review rejected" as validated
    Then The response code is 400

  Scenario: A published official test cannot be marked as validated
    Given I have a draft "OFFICIAL" test "Published review rejected" in subject "Official test review"
    And I add 5 valid questions worth 1 points each to test "Published review rejected"
    And I mark test "Published review rejected" as validated
    And I publish the test "Published review rejected" with public visibility "true"
    And The response code is 200
    And I login as "officialReviewer" with password "password"
    When I mark test "Published review rejected" as validated
    Then The response code is 400
