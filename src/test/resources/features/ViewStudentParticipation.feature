@us-adm-23
Feature: View student participation
  As an administrator, I want to rank tests by student participation so that I can see which content is used more or less.

  Rule: Administrators can rank published tests using student attempts
    Background:
      Given these tests exist for student participation
        | test           | subject   | type     | status    | public |
        | Repeated quiz  | Databases | OFFICIAL | PUBLISHED | true   |
        | Broad practice | Databases | CUSTOM   | PUBLISHED | true   |
        | Unused quiz    | Databases | CUSTOM   | PUBLISHED | false  |
        | Staff exercise | Databases | OFFICIAL | PUBLISHED | true   |
        | Other exam     | Networks  | OFFICIAL | PUBLISHED | true   |
        | Draft quiz     | Databases | CUSTOM   | DRAFT     | false  |
        | Retired exam   | Databases | OFFICIAL | WITHDRAWN | true   |
      And these attempts exist for student participation
        | test           | account | type       | status      | startedAt            |
        | Repeated quiz  | first   | REGULAR    | SUBMITTED   | 2000-01-09T23:59:59Z |
        | Repeated quiz  | first   | REGULAR    | IN_PROGRESS | 2000-01-10T00:00:00Z |
        | Repeated quiz  | first   | REGULAR    | ABANDONED   | 2000-01-11T23:59:59Z |
        | Broad practice | first   | REGULAR    | SUBMITTED   | 2000-01-10T12:00:00Z |
        | Broad practice | second  | REGULAR    | SUBMITTED   | 2000-01-12T00:00:00Z |
        | Broad practice | admin   | REGULAR    | SUBMITTED   | 2000-01-10T13:00:00Z |
        | Staff exercise | admin   | REGULAR    | SUBMITTED   | 2000-01-10T13:00:00Z |
        | Staff exercise | second  | VALIDATION | SUBMITTED   | 2000-01-10T14:00:00Z |
        | Other exam     | second  | REGULAR    | SUBMITTED   | 2000-01-09T12:00:00Z |
        | Retired exam   | second  | REGULAR    | SUBMITTED   | 2000-01-10T12:00:00Z |
      And I login as "admin" with password "password"

    Scenario: The default ranking counts repeats and keeps published tests with zero participation
      When I request student participation with these parameters
        | subject | Databases |
      Then The response code is 200
      And the student participation rows are
        | test           | attempts | uniqueStudents |
        | Repeated quiz  | 3        | 1              |
        | Broad practice | 2        | 2              |
        | Unused quiz    | 0        | 0              |
        | Staff exercise | 0        | 0              |

    Scenario Outline: An administrator can rank tests from most or least taken by either metric
      When I request student participation with these parameters
        | subject   | Databases   |
        | orderBy   | <metric>    |
        | direction | <direction> |
      Then The response code is 200
      And the student participation order is "<ranking>"

      Examples:
        | metric         | direction | ranking                                                   |
        | attempts       | asc       | Unused quiz, Staff exercise, Broad practice, Repeated quiz |
        | uniqueStudents | desc      | Broad practice, Repeated quiz, Unused quiz, Staff exercise |
        | uniqueStudents | asc       | Unused quiz, Staff exercise, Repeated quiz, Broad practice |

    Scenario: The type filter includes only published tests of the selected type
      When I request student participation with these parameters
        | type | OFFICIAL |
      Then The response code is 200
      And the student participation rows are
        | test           | attempts | uniqueStudents |
        | Repeated quiz  | 3        | 1              |
        | Other exam     | 1        | 1              |
        | Staff exercise | 0        | 0              |

    Scenario: The date filter counts starts on both boundary days and keeps tests with no activity in range
      When I request student participation with these parameters
        | from | 2000-01-10 |
        | to   | 2000-01-11 |
      Then The response code is 200
      And the student participation rows are
        | test           | attempts | uniqueStudents |
        | Repeated quiz  | 2        | 1              |
        | Broad practice | 1        | 1              |
        | Unused quiz    | 0        | 0              |
        | Staff exercise | 0        | 0              |
        | Other exam     | 0        | 0              |

    Scenario: Subject, type and date filters apply together
      When I request student participation with these parameters
        | subject | Databases  |
        | type    | OFFICIAL   |
        | from    | 2000-01-10 |
        | to      | 2000-01-11 |
      Then The response code is 200
      And the student participation rows are
        | test           | attempts | uniqueStudents |
        | Repeated quiz  | 2        | 1              |
        | Staff exercise | 0        | 0              |

    Scenario: A subject and type with no matching published tests return an empty ranking
      When I request student participation with these parameters
        | subject | Networks |
        | type    | CUSTOM   |
      Then The response code is 200
      And the student participation rows are
        | test | attempts | uniqueStudents |

  Rule: Participation filters and sorting must use supported values
    Scenario Outline: An invalid date range or sort option is rejected
      Given I login as "admin" with password "password"
      When I request student participation with these parameters
        | <parameter> | <value> |
      Then The response code is 400

      Examples:
        | parameter | value      |
        | from      | 2000-01-10 |
        | orderBy   | title      |
        | direction | sideways   |

  Rule: Participation rankings are restricted to administrators
    Scenario Outline: Only administrators can view student participation
      Given <viewer>
      When I request student participation
      Then The response code is <status>

      Examples:
        | viewer                                    | status |
        | I'm not logged in                         | 401    |
        | I login as "demo" with password "password" | 403    |
