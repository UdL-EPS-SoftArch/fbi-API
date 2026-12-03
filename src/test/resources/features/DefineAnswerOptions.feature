Feature: Define possible answers
  In order to let students select an answer while taking a test
  As the author of a test
  I want to add, edit and remove the answer options of a question

  Background:
    Given There is a subject named "Databases"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Practice SQL" in subject "Databases"
    And I add a question to test "Practice SQL" worth 1 points with 2 options, 1 of them correct

  Scenario: The author adds an option at the end of the question
    When I add the option "Option 3" to the question of test "Practice SQL"
    Then The response code is 201
    And The question of test "Practice SQL" has the options "Option 1, Option 2, Option 3" in this order

  Scenario: The author edits an option
    When I change the option "Option 2" of test "Practice SQL" to "SELECT * FROM users"
    Then The response code is 200
    And The question of test "Practice SQL" has the options "Option 1, SELECT * FROM users" in this order

  Scenario: The author removes an option
    Given I add the option "Option 3" to the question of test "Practice SQL"
    When I remove the option "Option 2" of test "Practice SQL"
    Then The response code is 204
    And The question of test "Practice SQL" has the options "Option 1, Option 3" in this order

  Scenario: Another user cannot see nor change the options of a draft test
    Given There is a registered user with username "another" and password "password" and email "another@sample.app"
    And I login as "another" with password "password"
    When I change the option "Option 2" of test "Practice SQL" to "Hacked"
    Then The response code is 404
    And The question of test "Practice SQL" has the options "Option 1, Option 2" in this order

  Scenario: Two identical options in the same question are rejected
    When I add the option "option 1" to the question of test "Practice SQL"
    Then The response code is 400
    And The error message is "Duplicate answer option"
    And The question of test "Practice SQL" has the options "Option 1, Option 2" in this order

  Scenario: An option cannot be renamed to the text of another option
    When I change the option "Option 2" of test "Practice SQL" to "Option 1"
    Then The response code is 400
    And The error message is "Duplicate answer option"

  Scenario: A question cannot have more than six options
    Given The question of test "Practice SQL" has 6 options
    When I add the option "Option 7" to the question of test "Practice SQL"
    Then The response code is 400
    And The error message is "A question can have at most six answer options"

  Scenario: A test with a question of more than six options cannot be published
    Given The question of test "Practice SQL" has 7 options
    When I publish the test "Practice SQL" with public visibility "true"
    Then The response code is 400
    And The error message is "has more than six answer options"
    And The test "Practice SQL" has status "DRAFT"

  Scenario: A test whose question has six options can be published
    Given The question of test "Practice SQL" has 6 options
    And I add 4 valid questions worth 1 points each to test "Practice SQL"
    When I publish the test "Practice SQL" with public visibility "true"
    Then The response code is 200
    And The test "Practice SQL" has status "PUBLISHED"
