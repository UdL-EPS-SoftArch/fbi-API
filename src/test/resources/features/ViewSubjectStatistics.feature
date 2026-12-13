@us-adm-24
Feature: View statistics by subject
  As an administrator, I want to view activity and results for a specific subject.

  Scenario: Changing the date range recalculates the indicators and official score distribution
    Given these tests exist for subject statistics
      | test            | subject   | type     | status    | publishedAt          |
      | Earlier exam    | Databases | OFFICIAL | PUBLISHED | 2000-01-01T00:00:00Z |
      | Official exam   | Databases | OFFICIAL | PUBLISHED | 2000-01-10T00:00:00Z |
      | Private quiz    | Databases | CUSTOM   | PUBLISHED | 2000-01-11T00:00:00Z |
      | Draft exam      | Databases | OFFICIAL | DRAFT     |                      |
      | Withdrawn exam  | Databases | OFFICIAL | WITHDRAWN | 2000-01-10T00:00:00Z |
      | Other exam      | Networks  | OFFICIAL | PUBLISHED | 2000-01-10T00:00:00Z |
    And these attempts exist for subject statistics
      | test           | account | type       | status      | startedAt            | score |
      | Earlier exam   | first   | REGULAR    | SUBMITTED   | 2000-01-09T23:59:59Z | 20    |
      | Official exam  | first   | REGULAR    | SUBMITTED   | 2000-01-11T08:00:00Z | 6     |
      | Earlier exam   | first   | REGULAR    | SUBMITTED   | 2000-01-10T00:00:00Z | 0     |
      | Official exam  | first   | REGULAR    | IN_PROGRESS | 2000-01-10T12:00:00Z |       |
      | Private quiz   | second  | REGULAR    | SUBMITTED   | 2000-01-11T10:00:00Z | 9     |
      | Private quiz   | second  | REGULAR    | SUBMITTED   | 2000-01-11T12:00:00Z |       |
      | Official exam  | first   | REGULAR    | SUBMITTED   | 2000-01-11T23:59:59Z | 6     |
      | Official exam  | third   | REGULAR    | SUBMITTED   | 2000-01-12T00:00:00Z | 30    |
      | Official exam  | admin   | REGULAR    | SUBMITTED   | 2000-01-10T13:00:00Z | 10    |
      | Official exam  | third   | VALIDATION | SUBMITTED   | 2000-01-10T14:00:00Z | 11    |
      | Withdrawn exam | third   | REGULAR    | SUBMITTED   | 2000-01-10T15:00:00Z | 12    |
      | Other exam     | third   | REGULAR    | SUBMITTED   | 2000-01-10T16:00:00Z | 13    |
    And I login as "admin" with password "password"
    When I request subject statistics for "Databases" from "2000-01-10" to "2000-01-11"
    Then The response code is 200
    And the subject statistics counts are 2 for tests, 6 for attempts and 2 for participating students
    And the subject average score is 5.25
    And the official score distribution is
      | score | count |
      | 0     | 1     |
      | 6     | 2     |
    When I request subject statistics for "Databases" from "2000-01-10" to "2000-01-10"
    Then The response code is 200
    And the subject statistics counts are 1 for tests, 2 for attempts and 1 for participating students
    And the subject average score is 0.0
    And the official score distribution is
      | score | count |
      | 0     | 1     |

  Scenario: A subject with a published exam and no attempts has empty results
    Given these tests exist for subject statistics
      | test        | subject  | type     | status    | publishedAt          |
      | Unused exam | Networks | OFFICIAL | PUBLISHED | 2000-01-10T00:00:00Z |
    And I login as "admin" with password "password"
    When I request subject statistics for "Networks" from "2000-01-10" to "2000-01-11"
    Then The response code is 200
    And the subject statistics counts are 1 for tests, 0 for attempts and 0 for participating students
    And the subject average score is null
    And the official score distribution is empty

  Scenario Outline: Only administrators can view subject statistics
    Given there is a subject named "Databases" for subject statistics
    And <viewer>
    When I request subject statistics for "Databases" from "2000-01-10" to "2000-01-11"
    Then The response code is <status>

    Examples:
      | viewer                                    | status |
      | I'm not logged in                         | 401    |
      | I login as "demo" with password "password" | 403    |

  Scenario: The subject is required
    Given I login as "admin" with password "password"
    When I request subject statistics for "" from "2000-01-10" to "2000-01-11"
    Then The response code is 400

  Scenario Outline: The date range must include two valid dates in order
    Given there is a subject named "Databases" for subject statistics
    And I login as "admin" with password "password"
    When I request subject statistics for "Databases" from "<from>" to "<to>"
    Then The response code is 400

    Examples:
      | from       | to         |
      |            | 2000-01-11 |
      | 2000-01-10 |            |
      | 2000-02-30 | 2000-03-01 |
      | 2000-01-10 | 2000-1-11  |
      | 2000-01-11 | 2000-01-10 |
