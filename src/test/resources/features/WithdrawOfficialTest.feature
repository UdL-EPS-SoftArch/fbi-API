@US-ADM-13
Feature: Temporarily withdraw an official test
  In order to stop new attempts while an error is reviewed or corrected
  As an administrator
  I want to withdraw a published official test and republish it later

  Scenario: A withdrawn official test cannot be taken until it is republished
    Given There is a subject named "Withdrawal subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Reviewed exam" in subject "Withdrawal subject"
    When I set the status of the test "Reviewed exam" to "WITHDRAWN" with confirmation "true"
    Then The response code is 409
    And The error message is "Only a published official test can be withdrawn"
    Given I add 5 valid questions worth 1 points each to test "Reviewed exam"
    And I mark test "Reviewed exam" as validated
    When I publish the test "Reviewed exam" with public visibility "true"
    Then The response code is 200
    When I set the status of the test "Reviewed exam" to "WITHDRAWN" with confirmation "false"
    Then The response code is 400
    When I set the status of the test "Reviewed exam" to "WITHDRAWN" with confirmation "true"
    Then The response code is 200
    And The test "Reviewed exam" has status "WITHDRAWN"
    Given I login as "demo" with password "password"
    Then The catalog does not list "Reviewed exam"
    When I start an attempt on the test "Reviewed exam" through its link
    Then The response code is 400
    Given I login as "admin" with password "password"
    When I publish the test "Reviewed exam" with public visibility "true"
    Then The response code is 200
    Given I login as "demo" with password "password"
    Then The catalog lists "Reviewed exam"
    When I start an attempt on the test "Reviewed exam" through its link
    Then The response code is 201
