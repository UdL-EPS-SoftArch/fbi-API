@us-adm-25
Feature: View statistics for a published test
  As an administrator, I want to view statistics for a published test to assess participation and results.

  Background:
    Given a "PUBLISHED" exam named "Statistics exam" exists for per-test statistics

  Scenario: Statistics use student attempts for the selected test and flag low correct-answer rates
    Given a "PUBLISHED" exam named "Other exam" exists for per-test statistics
    And these questions exist for per-test statistics
      | test            | question  | points |
      | Statistics exam | Basics   | 4      |
      | Statistics exam | Practice | 2      |
      | Statistics exam | Theory   | 1      |
      | Statistics exam | New      | 1      |
      | Other exam      | Control  | 100    |
    And these attempts exist for per-test statistics
      | test            | account | type       | status      | Basics  | Practice | Theory  | Control |
      | Statistics exam | first   | REGULAR    | SUBMITTED   | correct | correct  | correct |         |
      | Statistics exam | first   | REGULAR    | SUBMITTED   | wrong   | correct  | correct |         |
      | Statistics exam | second  | REGULAR    | SUBMITTED   | blank   | correct  | correct |         |
      | Statistics exam | second  | REGULAR    | SUBMITTED   | wrong   | wrong    | wrong   |         |
      | Statistics exam | first   | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | first   | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | second  | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | second  | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | first   | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | second  | REGULAR    | SUBMITTED   |         |          | wrong   |         |
      | Statistics exam | third   | REGULAR    | IN_PROGRESS | correct | correct  | correct |         |
      | Statistics exam | admin   | REGULAR    | SUBMITTED   | correct | correct  | correct |         |
      | Statistics exam | fourth  | VALIDATION | SUBMITTED   | correct | correct  | correct |         |
      | Other exam      | fifth   | REGULAR    | SUBMITTED   |         |          |         | correct |
    And I login as "admin" with password "password"
    When I request per-test statistics for "Statistics exam"
    Then The response code is 200
    And the per-test statistics show 11 attempts and 3 participating students
    And the per-test score statistics are
      | average | minimum | maximum |
      | 1.3     | 0       | 7       |
    And the per-question statistics are
      | question | correctRate | possiblyWrong |
      | Basics   | 25          | true          |
      | Practice | 75          | false         |
      | Theory   | 30          | false         |
      | New      | null        | false         |

  Scenario: Question statistics include older attempts with recorded answers or question order
    Given these questions exist for per-test statistics
      | test            | question | points |
      | Statistics exam | Basics   | 4      |
      | Statistics exam | New      | 1      |
    And these attempts exist for per-test statistics
      | test            | account | type    | status    | record        | Basics  |
      | Statistics exam | first   | REGULAR | SUBMITTED | answers only  | correct |
      | Statistics exam | first   | REGULAR | SUBMITTED | legacy order  | blank   |
      | Statistics exam | second  | REGULAR | SUBMITTED | snapshot only | correct |
      | Statistics exam | second  | REGULAR | SUBMITTED | snapshot only | wrong   |
    And I login as "admin" with password "password"
    When I request per-test statistics for "Statistics exam"
    Then The response code is 200
    And the per-question statistics are
      | question | correctRate | possiblyWrong |
      | Basics   | 50          | false         |
      | New      | null        | false         |

  Scenario: A published test without attempts has no scores or correct-answer rates
    Given these questions exist for per-test statistics
      | test            | question | points |
      | Statistics exam | Basics   | 4      |
    And I login as "admin" with password "password"
    When I request per-test statistics for "Statistics exam"
    Then The response code is 200
    And the per-test statistics show 0 attempts and 0 participating students
    And the per-test score statistics are
      | average | minimum | maximum |
      | null    | null    | null    |
    And the per-question statistics are
      | question | correctRate | possiblyWrong |
      | Basics   | null        | false         |

  Scenario Outline: Only administrators can view per-test statistics
    Given <viewer>
    When I request per-test statistics for "Statistics exam"
    Then The response code is <status>

    Examples:
      | viewer                                    | status |
      | I'm not logged in                         | 401    |
      | I login as "demo" with password "password" | 403    |

  Scenario Outline: Statistics are unavailable for a test that is not published
    Given a "<testStatus>" exam named "Unavailable exam" exists for per-test statistics
    And I login as "admin" with password "password"
    When I request per-test statistics for "Unavailable exam"
    Then The response code is 404

    Examples:
      | testStatus |
      | DRAFT      |
      | WITHDRAWN  |

  Scenario: Statistics are unavailable for a nonexistent test
    Given I login as "admin" with password "password"
    When I request per-test statistics for a nonexistent test
    Then The response code is 404
