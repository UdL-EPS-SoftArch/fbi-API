@us-est-12
Feature: Practice with custom tests

  Background:
    Given There is a subject named "Custom test practice"

  Scenario Outline: An authenticated user receives a graded result for a published custom test
    Given There is a registered user with username "practice-guest" and password "password" and email "practice-guest@example.test"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "<test>" in subject "Custom test practice"
    And I add a question to test "<test>" worth 2 points with 2 options, 1 of them correct
    And I add a question to test "<test>" worth 3 points with 2 options, 1 of them correct
    And I add a question to test "<test>" worth 5 points with 2 options, 1 of them correct
    And I add 2 valid questions worth 0 points each to test "<test>"
    When I publish the test "<test>" with public visibility "<public>"
    Then The response code is 200
    Given I login as "<participant>" with password "password"
    When I open the detail page of the test "<test>"
    Then The response code is 200
    And I can read the 5 questions and their options for "<test>"
    When I complete a practice attempt on "<test>"
    Then The response code is 200
    When I retrieve the completed practice attempt
    Then The response code is 200
    And the results summary has 2 of 10 points with one correct, one incorrect and 3 unanswered

    Examples:
      | test                   | public | participant    |
      | Own public practice    | true   | demo           |
      | Shared private test    | false  | practice-guest |
      | Administrator practice | true   | admin          |

  Scenario: Every retake appears as a separate practice result without affecting either leaderboard
    Given There is a registered user with username "practice-retaker" and password "password" and email "practice-retaker@example.test"
    And I login as "practice-retaker" with password "password"
    And I have a draft "CUSTOM" test "Repeatable practice" in subject "Custom test practice"
    And I add a question to test "Repeatable practice" worth 2 points with 2 options, 1 of them correct
    And I add a question to test "Repeatable practice" worth 3 points with 2 options, 1 of them correct
    And I add 3 valid questions worth 0 points each to test "Repeatable practice"
    When I publish the test "Repeatable practice" with public visibility "true"
    Then The response code is 200
    When I complete a practice attempt on "Repeatable practice"
    Then The response code is 200
    When I complete a practice attempt on "Repeatable practice"
    Then The response code is 200
    When I complete a practice attempt on "Repeatable practice"
    Then The response code is 200
    And I have no entries on the global or subject leaderboard
    When I open my practice attempt history
    Then my history contains the submitted practice results, totaling 3

  Scenario: An existing custom test result is identified as practice
    Given There is a registered user with username "practice-history" and password "password" and email "practice-history@example.test"
    And I login as "practice-history" with password "password"
    And I have a draft "CUSTOM" test "Previously taken practice" in subject "Custom test practice"
    And I add a question to test "Previously taken practice" worth 2 points with 2 options, 1 of them correct
    And I add a question to test "Previously taken practice" worth 3 points with 2 options, 1 of them correct
    And I add 3 valid questions worth 0 points each to test "Previously taken practice"
    When I publish the test "Previously taken practice" with public visibility "true"
    Then The response code is 200
    Given I have an older submitted result on "Previously taken practice"
    When I open my practice attempt history
    Then my history contains the submitted practice results, totaling 1

  Scenario Outline: An author can preview a draft without creating an attempt
    Given I login as "<author>" with password "password"
    And I have a draft "CUSTOM" test "<draft>" in subject "Custom test practice"
    And I add a question to test "<draft>" worth 2 points with 2 options, 1 of them correct
    And I add a question to test "<draft>" worth 3 points with 2 options, 1 of them correct
    When I submit a grading preview of "<draft>"
    Then The response code is 201
    And The preview score is 2 and no attempt or answer was saved
    When I try to take the test "<draft>"
    Then The response code is 403
    And no attempt on "<draft>" appears in history

    Examples:
      | author | draft                    |
      | demo   | Student's draft practice |
      | admin  | Admin's draft practice   |
