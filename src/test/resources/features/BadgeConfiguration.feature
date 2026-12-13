@US-ADM-26
Feature: Create and configure badges
  As an administrator
  I want to configure badges for measurable achievements in official tests
  So that students can see the requirements for earning them

  Background:
    Given I login as "admin" with password "password"

  Scenario: The editor can load the supported badge requirement types
    Given I'm not logged in
    When I request the available badge requirement types
    Then The response code is 200
    And the response lists only the supported official-test requirement types

  Scenario Outline: A new badge appears in the student's badge requirements
    When I create a badge with requirement type "<type>" and value "<value>"
    Then The response code is 201
    And the created badge has the submitted name, description, icon and requirement
    When I view the badge configuration as a student
    Then The response code is 200
    And the student's badge list shows the new badge as pending

    Examples:
      | type                     | value |
      | OFFICIAL_TESTS_COMPLETED | 2     |
      | PERFECT_SCORES           | 0     |
      | OFFICIAL_SCORE_TOTAL     | 101   |

  Scenario Outline: An administrator cannot create a badge with an invalid requirement
    When I create a badge with requirement type "<type>" and value "<value>"
    Then The response code is 400
    And the invalid badge was not created

    Examples:
      | type                     | value   |
      | time spent studying      | 2       |
      | OFFICIAL_TESTS_COMPLETED | -1      |
      | OFFICIAL_TESTS_COMPLETED | -0.5    |
      | OFFICIAL_TESTS_COMPLETED | missing |

  Scenario Outline: A rejected edit leaves the saved badge configuration intact
    Given a badge is configured for completing one official test
    When I edit the badge with requirement type "<type>" and value "<value>"
    Then The response code is 400
    And the badge still has its original configuration

    Examples:
      | type                     | value |
      | time spent studying      | 2     |
      | OFFICIAL_TESTS_COMPLETED | -1    |
      | OFFICIAL_TESTS_COMPLETED | -0.5  |
      | OFFICIAL_TESTS_COMPLETED | null  |

  Scenario: A student keeps their original award after the badge requirement changes
    Given a badge is configured for completing one official test
    And the student has already earned that badge
    When I edit the badge with requirement type "PERFECT_SCORES" and value "50"
    Then The response code is 200
    And the edited badge has the submitted name, description, icon and requirement
    When I view the badge configuration as a student
    Then The response code is 200
    And the student's badge list shows the updated requirement as earned
    And the student still has the same award and earn date
