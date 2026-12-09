@us-adm-22
Feature: View general platform statistics
  As an administrator, I want to monitor the platform's usage over a selected date range.

  Scenario: Changing the range recalculates every indicator from student activity and publications
    Given these accounts were registered for general statistics
      | account    | role    | createdAt            |
      | older      | STUDENT | 1999-12-31T23:59:59Z |
      | early      | STUDENT | 2000-01-01T00:00:00Z |
      | middle     | STUDENT | 2000-01-25T10:00:00Z |
      | recent     | STUDENT | 2000-01-26T00:00:00Z |
      | latest     | STUDENT | 2000-02-01T23:59:59Z |
      | after      | STUDENT | 2000-02-02T00:00:00Z |
      | reviewer   | ADMIN   | 2000-01-26T11:00:00Z |
      | validation | STUDENT | 1999-12-31T12:00:00Z |
    And these tests exist for general statistics
      | test      | author   | type     | status    | public | publishedAt          |
      | official  | reviewer | OFFICIAL | PUBLISHED | true   | 2000-01-01T00:00:00Z |
      | custom    | recent   | CUSTOM   | PUBLISHED | false  | 2000-02-01T23:59:59Z |
      | later     | reviewer | OFFICIAL | PUBLISHED | true   | 2000-02-02T00:00:00Z |
      | draft     | reviewer | OFFICIAL | DRAFT     | false  |                     |
      | withdrawn | recent   | CUSTOM   | WITHDRAWN | false  | 2000-01-26T09:00:00Z |
    And these attempts exist for general statistics
      | account    | test     | type       | status      | startedAt            |
      | older      | official | REGULAR    | SUBMITTED   | 2000-01-02T12:00:00Z |
      | early      | official | REGULAR    | SUBMITTED   | 2000-01-03T00:00:00Z |
      | middle     | official | REGULAR    | SUBMITTED   | 2000-01-25T23:59:59Z |
      | recent     | official | REGULAR    | ABANDONED   | 2000-01-26T00:00:00Z |
      | recent     | official | REGULAR    | IN_PROGRESS | 2000-01-26T17:00:00Z |
      | latest     | official | REGULAR    | SUBMITTED   | 2000-02-01T23:59:59Z |
      | after      | later    | REGULAR    | SUBMITTED   | 2000-02-02T00:00:00Z |
      | reviewer   | official | REGULAR    | SUBMITTED   | 2000-01-26T13:00:00Z |
      | validation | draft    | VALIDATION | SUBMITTED   | 2000-01-26T14:00:00Z |
    And I login as "admin" with password "password"
    When I request general statistics from "2000-01-01" to "2000-02-01"
    Then The response code is 200
    And general statistics show 4 for registrations, 2 for active in 7 days, 4 for active in 30 days, 1 for published official tests and 1 for published custom tests
    And the only days with attempts in general statistics are
      | date       | count |
      | 2000-01-02 | 1     |
      | 2000-01-03 | 1     |
      | 2000-01-25 | 1     |
      | 2000-01-26 | 2     |
      | 2000-02-01 | 1     |
    When I request general statistics from "2000-01-26" to "2000-01-26"
    Then The response code is 200
    And general statistics show 1 for registrations, 1 for active in 7 days, 1 for active in 30 days, 0 for published official tests and 0 for published custom tests
    And the only days with attempts in general statistics are
      | date       | count |
      | 2000-01-26 | 2     |

  Scenario: A range with no data has zero for every indicator and day
    Given I login as "admin" with password "password"
    When I request general statistics from "2000-03-01" to "2000-03-03"
    Then The response code is 200
    And general statistics show 0 for registrations, 0 for active in 7 days, 0 for active in 30 days, 0 for published official tests and 0 for published custom tests
    And every day has zero attempts in general statistics

  Scenario Outline: Only administrators can view general statistics
    Given <viewer>
    When I request general statistics from "2000-01-01" to "2000-02-01"
    Then The response code is <status>

    Examples:
      | viewer                                     | status |
      | I'm not logged in                          | 401    |
      | I login as "demo" with password "password"  | 403    |

  Scenario Outline: General statistics require a valid date range
    Given I login as "admin" with password "password"
    When I request general statistics from "<from>" to "<to>"
    Then The response code is 400

    Examples:
      | from       | to         |
      |            | 2000-02-01 |
      | 2000-01-01 |            |
      | 2000-02-30 | 2000-03-01 |
      | 2000-01-01 | 2000-2-01  |
      | 2000-02-01 | 2000-01-01 |
