@US-EST-23
Feature: Check publication requirements
  Authors can check whether their tests are ready, and publication enforces the same rules.

  Background:
    Given There is a subject named "Databases"

  @publication-threshold
  Scenario Outline: A test one question below the minimum cannot be published
    Given I login as "<author>" with password "password"
    And I have a draft "<type>" test "Below minimum <type>" in subject "Databases"
    And The draft test "Below minimum <type>" is public
    And The test "Below minimum <type>" has one fewer question than the publication minimum
    When I open the publication check of test "Below minimum <type>"
    Then The response code is 200
    And I remember the publication checklist
    When I publish the test "Below minimum <type>" with public visibility "true"
    Then The response code is 400
    And The publication check is not publishable
    And The publication failures for test "Below minimum <type>" are exactly
      | code          | field     | question |
      | HAS_QUESTIONS | questions |          |
    And The failed requirements match the remembered checklist
    And The test "Below minimum <type>" has status "DRAFT"

    Examples:
      | author | type     |
      | demo   | CUSTOM   |
      | admin  | OFFICIAL |

  @publication-threshold
  Scenario Outline: A test at the minimum with valid questions can be published
    Given I login as "<author>" with password "password"
    And I have a draft "<type>" test "At minimum <type>" in subject "Databases"
    And The draft test "At minimum <type>" is public
    And The test "At minimum <type>" meets the minimum with two and six option questions and a zero-point question
    When I open the publication check of test "At minimum <type>"
    Then The response code is 200
    And The publication check is publishable
    And The test "At minimum <type>" has status "DRAFT"
    When I publish the unvalidated test "At minimum <type>" confirming the warning
    Then The response code is 200
    And The test "At minimum <type>" has status "PUBLISHED"

    Examples:
      | author | type     |
      | demo   | CUSTOM   |
      | admin  | OFFICIAL |

  Scenario: Every invalid question rule is reported in the checklist and the publication rejection
    Given I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Invalid publication questions" in subject "Databases"
    And I add a question to test "Invalid publication questions" worth 2 points with 1 options, 0 of them correct
    And I add a question to test "Invalid publication questions" worth 2 points with 7 options, 2 of them correct
    And I add a question to test "Invalid publication questions" worth 2 points with 2 options, 1 of them correct
    And I add 2 valid questions worth 1 points each to test "Invalid publication questions"
    And Question 3 of test "Invalid publication questions" has a stored blank statement and negative score
    When I open the publication check of test "Invalid publication questions"
    Then The response code is 200
    And I remember the publication checklist
    When I publish the test "Invalid publication questions" with public visibility "true"
    Then The response code is 400
    And The publication check is not publishable
    And The publication failures for test "Invalid publication questions" are exactly
      | code                   | field | question |
      | MIN_OPTIONS            |       | 1        |
      | ONE_CORRECT_OPTION     |       | 1        |
      | MAX_OPTIONS            |       | 2        |
      | ONE_CORRECT_OPTION     |       | 2        |
      | QUESTION_TEXT_REQUIRED |       | 3        |
      | NON_NEGATIVE_SCORE     |       | 3        |
    And The failed requirements match the remembered checklist
    And The test "Invalid publication questions" has status "DRAFT"

  Scenario: A publication request identifies both missing test fields
    Given I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Missing publication fields" in subject "Databases"
    And I add 5 valid questions worth 1 points each to test "Missing publication fields"
    When I publish the test "Missing publication fields" with a blank title and no subject
    Then The response code is 400
    And The publication check is not publishable
    And The publication failures for test "Missing publication fields" are exactly
      | code             | field   | question |
      | TITLE_REQUIRED   | title   |          |
      | SUBJECT_REQUIRED | subject |          |
    And The test "Missing publication fields" has status "DRAFT"

  Scenario: A private official test with no scorable questions reports both failures
    Given I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Unscored official publication" in subject "Databases"
    And I add 5 valid questions worth 0 points each to test "Unscored official publication"
    And The test "Unscored official publication" has a maximum score of 0
    When I open the publication check of test "Unscored official publication"
    Then The response code is 200
    And I remember the publication checklist
    When I publish the test "Unscored official publication" with public visibility "false"
    Then The response code is 400
    And The publication check is not publishable
    And The publication failures for test "Unscored official publication" are exactly
      | code               | field    | question |
      | POSITIVE_MAX_SCORE | maxScore |          |
      | OFFICIAL_PUBLIC    | isPublic |          |
    And The failed requirements match the remembered checklist
    And The test "Unscored official publication" has status "DRAFT"
