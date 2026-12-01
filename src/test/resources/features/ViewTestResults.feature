@us-est-03
Feature: View submitted test results

  Background:
    Given a published official attempt test with three questions

  Scenario Outline: The owner sees the results after confirming submission
    Given a <role> answers two questions of the results attempt
    When the confirmation attempt is submitted
    And I retrieve the results attempt
    Then The response code is 200
    And the results summary has 2 of 9 points with one correct, one incorrect and one unanswered question

    Examples:
      | role    |
      | student |
      | admin   |

  Scenario: History shows the original results after the test is edited
    Given a student answers two questions of the results attempt
    And the confirmation attempt is submitted
    When the test author changes the score of the first results question to 7
    And the owner opens the results attempt from their history
    Then The response code is 200
    And the results summary has 2 of 9 points with one correct, one incorrect and one unanswered question

  Scenario Outline: Access to a submitted attempt depends on the viewer's role
    Given a student answers two questions of the results attempt
    And the confirmation attempt is submitted
    And I login as "<viewer>" with password "password"
    When I retrieve the results attempt
    Then The response code is <status>

    Examples:
      | viewer | status |
      | demo   | 403    |
      | admin  | 200    |

  Scenario: A visitor must authenticate to see results
    Given a student answers two questions of the results attempt
    And the confirmation attempt is submitted
    And I'm not logged in
    When I retrieve the results attempt
    Then The response code is 401

  Scenario: An in-progress attempt remains hidden from another student
    Given a student answers two questions of the results attempt
    And I login as "demo" with password "password"
    When I retrieve the results attempt
    Then The response code is 404
