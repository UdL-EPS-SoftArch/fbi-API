@US-ADM-03
Feature: Confirm sensitive administrative actions

  Background:
    Given I login as "admin" with password "password"

  Scenario Outline: Deleting a subject requires explicit confirmation and its exact name
    Given the sensitive action subject is "Álgebra Lineal"
    When I delete that subject with flag "<flag>" and confirmation "<confirmation>"
    Then The response code is 400
    And The subject "Álgebra Lineal" exists and is active

    Examples:
      | flag  | confirmation  |
      |       | Álgebra Lineal |
      | false | Álgebra Lineal |
      | true  |               |
      | true  | álgebra lineal |

  Scenario: Deleting an empty subject succeeds with its exact name
    Given the sensitive action subject is "Álgebra Lineal"
    When I delete that subject with flag "true" and confirmation "Álgebra Lineal"
    Then The response code is 204
    And There is no subject named "Álgebra Lineal"

  Scenario: Confirmation cannot delete a subject with tests
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "DRAFT" "OFFICIAL" test
    When I delete that subject with flag "true" and confirmation "Álgebra Lineal"
    Then The response code is 409
    And The subject "Álgebra Lineal" exists and is active
    And the sensitive action test remains "DRAFT" with an attempt count of 0

  Scenario Outline: Archiving a subject requires explicit confirmation
    Given the sensitive action subject is "Álgebra Lineal"
    When I archive that subject via "<method>" with flag "<flag>"
    Then The response code is 400
    And The subject "Álgebra Lineal" exists and is active

    Examples:
      | method | flag  |
      | PATCH  |       |
      | PATCH  | false |
      | PUT    |       |
      | PUT    | false |

  Scenario Outline: An explicitly confirmed subject archive succeeds
    Given the sensitive action subject is "Álgebra Lineal"
    When I archive that subject via "<method>" with flag "true"
    Then The response code is 200
    And The subject "Álgebra Lineal" is archived

    Examples:
      | method |
      | PATCH  |
      | PUT    |

  Scenario Outline: Deleting an official test requires explicit confirmation
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "DRAFT" "OFFICIAL" test
    When I delete that test with flag "<flag>"
    Then The response code is 400
    And the sensitive action test remains "DRAFT" with an attempt count of 0

    Examples:
      | flag  |
      |       |
      | false |

  Scenario: An explicitly confirmed official test without attempts can be deleted
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "DRAFT" "OFFICIAL" test
    When I delete that test with flag "true"
    Then The response code is 204
    And the sensitive action test has been deleted

  Scenario: Confirmation cannot delete an official test with attempts
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "PUBLISHED" "OFFICIAL" test
    And a student has submitted an attempt on that test
    When I delete that test with flag "true"
    Then The response code is 409
    And the sensitive action test remains "PUBLISHED" with an attempt count of 1

  Scenario Outline: Withdrawing a test requires explicit confirmation
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "PUBLISHED" "<type>" test
    And a student has submitted an attempt on that test
    When I withdraw that test via "<method>" with flag "<flag>"
    Then The response code is 400
    And the sensitive action test remains "PUBLISHED" with an attempt count of 1

    Examples:
      | type     | method | flag  |
      | OFFICIAL | PATCH  |       |
      | OFFICIAL | PATCH  | false |
      | OFFICIAL | PUT    |       |
      | OFFICIAL | PUT    | false |
      | CUSTOM   | PATCH  |       |
      | CUSTOM   | PATCH  | false |
      | CUSTOM   | PUT    |       |
      | CUSTOM   | PUT    | false |

  Scenario Outline: An explicitly confirmed withdrawal preserves submitted attempts
    Given the sensitive action subject is "Álgebra Lineal"
    And that subject has a "PUBLISHED" "<type>" test
    And a student has submitted an attempt on that test
    When I withdraw that test via "<method>" with flag "true"
    Then The response code is 200
    And the sensitive action test remains "WITHDRAWN" with an attempt count of 1

    Examples:
      | type     | method |
      | OFFICIAL | PATCH  |
      | OFFICIAL | PUT    |
      | CUSTOM   | PATCH  |
      | CUSTOM   | PUT    |

  Scenario Outline: Closing a leaderboard period requires explicit confirmation and its exact start timestamp
    Given I remember the current leaderboard period starting at "2025-01-01T00:00:00Z"
    When I close that leaderboard period with flag "<flag>" and typed text "<confirmation>"
    Then The response code is 400
    And the remembered leaderboard period is still active

    Examples:
      | flag  | confirmation        |
      |       | 2025-01-01T00:00:00Z |
      | false | 2025-01-01T00:00:00Z |
      | true  |                     |
      | true  | CLOSE               |
      | true  | 2000-01-01T00:00:00Z |

  Scenario: Closing a leaderboard period succeeds with its exact start timestamp
    Given I remember the current leaderboard period starting at "2025-01-01T00:00:00Z"
    When I close that leaderboard period with flag "true" and typed text "2025-01-01T00:00:00Z"
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends

  Scenario: Closing a period without a start timestamp requires the initial period label
    Given I remember the current leaderboard period
    When I close that leaderboard period with flag "true" and typed text "Periodo inicial"
    Then The response code is 201
    And exactly one new active leaderboard period starts when the remembered period ends
