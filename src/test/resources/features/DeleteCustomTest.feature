@US-EST-09
Feature: Delete my own custom test
  In order to remove content I no longer need
  As the author of a custom test
  I want to delete a test I created without destroying stored results

  Scenario: Only the author can delete a custom test, and only while nobody has attempted it
    Given There is a registered user with username "stranger" and password "password" and email "stranger@sample.app"
    And There is a subject named "Deletion subject"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Disposable quiz" in subject "Deletion subject"
    And I add a question to test "Disposable quiz" worth 5 points with 2 options, 1 of them correct
    And The test "Disposable quiz" is publicly published
    And I have a draft "CUSTOM" test "Attempted quiz" in subject "Deletion subject"
    And The test "Attempted quiz" is publicly published
    And Someone has an unfinished attempt on the test "Attempted quiz"
    When I login as "stranger" with password "password"
    And I delete the test "Disposable quiz"
    Then The response code is 403
    When I login as "demo" with password "password"
    And I delete the test "Attempted quiz"
    Then The response code is 409
    And The error message is "This test cannot be deleted because it has 1 attempt; make it private instead"
    When I delete the test "Disposable quiz"
    Then The response code is 204
    And The test "Disposable quiz" is not listed in "catalog"
    And The test "Disposable quiz" is not listed in "myTests"
    And The test "Attempted quiz" is listed in "myTests"
