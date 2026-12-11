@US-ADM-36
Feature: Manage featured tests on the home page

  Background:
    Given these tests exist for the home feed
      | title            | subject      | type     | status    | public |
      | Upcoming exam    | Architecture | OFFICIAL | PUBLISHED | true   |
      | Revision quiz    | Architecture | CUSTOM   | PUBLISHED | true   |
      | Popular practice | Architecture | CUSTOM   | PUBLISHED | true   |
      | Database basics  | Databases    | CUSTOM   | PUBLISHED | true   |
      | SQL practice     | Databases    | CUSTOM   | PUBLISHED | true   |
      | Network review   | Networks     | OFFICIAL | PUBLISHED | true   |
      | Routing practice | Networks     | CUSTOM   | PUBLISHED | true   |

  Scenario: A manually featured test takes precedence over recent popularity
    Given the same student has these attempts for the home feed
      | title            | type    | status    | days since start | days since submission | count |
      | Popular practice | REGULAR | SUBMITTED | 2                | 1                     | 1     |
    And I login as "admin" with password "password"
    When I save the featured selection "Upcoming exam"
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title         | subject      | type     |
      | Upcoming exam | Architecture | OFFICIAL |

    Given I login as "admin" with password "password"
    When I save the featured selection ""
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title            | subject      | type   |
      | Popular practice | Architecture | CUSTOM |

  Scenario: Reordering featured tests changes the order on the home page
    Given I login as "admin" with password "password"
    When I save the featured selection "Upcoming exam, Revision quiz"
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title         | subject      | type     |
      | Upcoming exam | Architecture | OFFICIAL |
      | Revision quiz | Architecture | CUSTOM   |

    Given I login as "admin" with password "password"
    When I save the featured selection "Revision quiz, Upcoming exam"
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title         | subject      | type     |
      | Revision quiz | Architecture | CUSTOM   |
      | Upcoming exam | Architecture | OFFICIAL |

  Scenario Outline: A featured test disappears when it is <change>
    Given I login as "admin" with password "password"
    When I save the featured selection "<title>, Database basics"
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title           | subject      | type   |
      | <title>         | Architecture | <type> |
      | Database basics | Databases    | CUSTOM |

    Given I login as "admin" with password "password"
    When I confirm the change to home test "<title>" with '<update>'
    Then The response code is 200
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title           | subject   | type   |
      | Database basics | Databases | CUSTOM |

    Examples:
      | change       | title         | type     | update                 |
      | withdrawn    | Upcoming exam | OFFICIAL | {"status":"WITHDRAWN"} |
      | made private | Revision quiz | CUSTOM   | {"isPublic":false}     |

  Scenario: Rejecting a seventh featured test preserves the previous six and their order
    Given I login as "admin" with password "password"
    When I save the featured selection "Network review, Upcoming exam, Revision quiz, Popular practice, Database basics, SQL practice"
    Then The response code is 201
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title            | subject      | type     |
      | Network review   | Networks     | OFFICIAL |
      | Upcoming exam    | Architecture | OFFICIAL |
      | Revision quiz    | Architecture | CUSTOM   |
      | Popular practice | Architecture | CUSTOM   |
      | Database basics  | Databases    | CUSTOM   |
      | SQL practice     | Databases    | CUSTOM   |

    Given I login as "admin" with password "password"
    When I save the featured selection "Routing practice, SQL practice, Database basics, Popular practice, Revision quiz, Upcoming exam, Network review"
    Then The response code is 400
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the featured feed contains these tests in order
      | title            | subject      | type     |
      | Network review   | Networks     | OFFICIAL |
      | Upcoming exam    | Architecture | OFFICIAL |
      | Revision quiz    | Architecture | CUSTOM   |
      | Popular practice | Architecture | CUSTOM   |
      | Database basics  | Databases    | CUSTOM   |
      | SQL practice     | Databases    | CUSTOM   |

  Scenario: A selection cannot include tests that are private or unpublished
    Given these tests exist for the home feed
      | title           | subject      | type   | status    | public |
      | Private review  | Architecture | CUSTOM | PUBLISHED | false  |
      | Draft review    | Architecture | CUSTOM | DRAFT     | true   |
    And I login as "admin" with password "password"
    When I save the featured selection "Upcoming exam, Private review"
    Then The response code is 400
    When I save the featured selection "Draft review"
    Then The response code is 400
    Given I'm not logged in
    When I request the home resource "/featuredTests"
    Then The response code is 200
    And the home collection "tests" is empty

  Scenario: A student cannot save featured tests
    Given I login as "demo" with password "password"
    When I save the featured selection "Revision quiz"
    Then The response code is 403
