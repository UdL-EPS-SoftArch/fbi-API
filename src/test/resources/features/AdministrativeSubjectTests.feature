@us-adm-07
Feature: View a subject's tests as an administrator

  Background:
    Given the administrative subject test fixtures exist

  Scenario: An administrator sees every manageable test for the selected subject
    Given I login as "admin" with password "password"
    When I request administrative tests for "Algebra" with type "" and status ""
    Then The response code is 200
    And the administrative test list contains exactly "Official draft,Official published,Official withdrawn,Custom published,Custom withdrawn"
    And the administrative row for "Official published" has type "OFFICIAL", status "PUBLISHED", author "admin" and 2 attempts
    And the administrative row for "Custom withdrawn" has type "CUSTOM", status "WITHDRAWN", author "subject-tests-student" and 0 attempts

  Scenario Outline: An administrator filters the subject's tests
    Given I login as "admin" with password "password"
    When I request administrative tests for "Algebra" with type "<type>" and status "<status>"
    Then The response code is 200
    And the administrative test list contains exactly "<titles>"

    Examples:
      | type   | status    | titles                              |
      | CUSTOM |           | Custom published,Custom withdrawn   |
      |        | WITHDRAWN | Official withdrawn,Custom withdrawn |
      | CUSTOM | PUBLISHED | Custom published                    |
      |        | DRAFT     | Official draft                       |
      | CUSTOM | DRAFT     |                                      |

  Scenario: A subject with no tests returns an empty page
    Given I login as "admin" with password "password"
    When I request administrative tests for "Geometry" with type "" and status ""
    Then The response code is 200
    And the administrative test list contains exactly ""

  Scenario: A student cannot access the administrative test list
    Given I login as "subject-tests-student" with password "password"
    When I request administrative tests for "Algebra" with type "" and status ""
    Then The response code is 403
