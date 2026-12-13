@US-EST-11
Feature: View the status of my custom tests
  As a student or administrator who authors custom tests
  I want to see and filter their statuses so I can manage their availability

  Background:
    Given There is a subject named "My tests SQL"

  Scenario Outline: An author sees only their own custom tests and their statuses
    Given I sign in as a custom test author with role "<role>"
    And these tests are available for the My tests list
      | title           | owner  | type     | status    | public |
      | My draft        | author | CUSTOM   | DRAFT     | false  |
      | My public test  | author | CUSTOM   | PUBLISHED | true   |
      | My private test | author | CUSTOM   | PUBLISHED | false  |
      | My retired test | author | CUSTOM   | WITHDRAWN | true   |
      | Official exam   | author | OFFICIAL | PUBLISHED | true   |
      | Another test   | other  | CUSTOM   | PUBLISHED | true   |
    When I open My tests
    Then The response code is 200
    And My tests lists exactly these test statuses
      | title           | status    | public |
      | My draft        | DRAFT     |        |
      | My public test  | PUBLISHED | true   |
      | My private test | PUBLISHED | false  |
      | My retired test | WITHDRAWN |        |

    Examples:
      | role    |
      | STUDENT |
      | ADMIN   |

  Scenario: My tests requires authentication
    Given I'm not logged in
    When I open My tests
    Then The response code is 401

  Scenario Outline: The status filter applies before pagination
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title           | owner  | type   | status    | public |
      | A draft         | author | CUSTOM | DRAFT     | false  |
      | B public test   | author | CUSTOM | PUBLISHED | true   |
      | C private test  | author | CUSTOM | PUBLISHED | false  |
      | D retired test  | author | CUSTOM | WITHDRAWN | true   |
      | E another test  | other  | CUSTOM | PUBLISHED | true   |
    When I filter My tests by "<status>" on page 0 of size 2 sorted by title
    Then The response code is 200
    And My tests has <total> matching tests
    And My tests lists only "<titles>" with status "<status>"

    Examples:
      | status    | total | titles                        |
      | DRAFT     | 1     | A draft                       |
      | PUBLISHED | 2     | B public test, C private test |
      | WITHDRAWN | 1     | D retired test                |

  Scenario: A valid draft appears as published after publishing
    Given I sign in as a custom test author with role "STUDENT"
    And I have a draft "CUSTOM" test "My tests publication" in subject "My tests SQL"
    And I add 5 valid questions worth 1 points each to test "My tests publication"
    When I publish the test "My tests publication" with public visibility "true"
    Then The response code is 200
    And The test "My tests publication" has status "PUBLISHED"
    When I open My tests
    Then The response code is 200
    And My tests lists exactly these test statuses
      | title                | status    | public |
      | My tests publication | PUBLISHED | true   |

  Scenario Outline: A published test can change its visibility in either direction
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title          | owner  | type   | status    | public   |
      | My shared test | author | CUSTOM | PUBLISHED | <before> |
    When I update my test "My shared test" with '{"isPublic": <after>}'
    Then The response code is 200
    When I open My tests
    Then The response code is 200
    And My tests lists exactly these test statuses
      | title          | status    | public  |
      | My shared test | PUBLISHED | <after> |

    Examples:
      | before | after |
      | true   | false |
      | false  | true  |

  Scenario: A published custom test cannot return to draft
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title          | owner  | type   | status    | public |
      | My shared test | author | CUSTOM | PUBLISHED | true   |
    When I update my test "My shared test" with '{"status": "DRAFT"}'
    Then The response code is 400
    And My test "My shared test" has stored status "PUBLISHED"

  Scenario: A student cannot create a test already withdrawn by moderation
    Given I sign in as a custom test author with role "STUDENT"
    When I try to create a custom test already withdrawn by moderation
    Then The response code is 403

  Scenario: A student cannot withdraw an existing test by moderation
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title           | owner  | type   | status    | public |
      | Test to protect | author | CUSTOM | PUBLISHED | true   |
    When I update my test "Test to protect" with '{"status": "WITHDRAWN", "moderationReason": "Inappropriate content"}'
    Then The response code is 403
    And My test "Test to protect" has stored status "PUBLISHED"

  Scenario Outline: Moderation withdrawal requires a reason
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title            | owner  | type   | status    | public |
      | Reason required  | author | CUSTOM | PUBLISHED | true   |
    And I login as "admin" with password "password"
    When I confirm the update to my test "Reason required" with '<body>'
    Then The response code is 400
    And My test "Reason required" has stored status "PUBLISHED"

    Examples:
      | body                                                  |
      | {"status": "WITHDRAWN"}                                |
      | {"status": "WITHDRAWN", "moderationReason": "   "}      |

  Scenario Outline: The author sees the administrator's moderation reason
    Given I sign in as a custom test author with role "<role>"
    And these tests are available for the My tests list
      | title             | owner  | type   | status    | public |
      | Moderated content | author | CUSTOM | PUBLISHED | true   |
    And I login as "admin" with password "password"
    When I confirm the update to my test "Moderated content" with '{"status": "WITHDRAWN", "moderationReason": "Inappropriate content"}'
    Then The response code is 200
    And My test "Moderated content" has stored status "WITHDRAWN"
    When I sign back in as the custom test author
    And I open My tests
    Then The response code is 200
    And My tests lists exactly these test statuses
      | title             | status    | public |
      | Moderated content | WITHDRAWN |        |
    And My tests shows the moderation reason "Inappropriate content" for "Moderated content"

    Examples:
      | role    |
      | STUDENT |
      | ADMIN   |

  Scenario Outline: A moderation withdrawal is final for the author
    Given I sign in as a custom test author with role "<role>"
    And I have a draft "CUSTOM" test "<title>" in subject "My tests SQL"
    And I add a question to test "<title>" worth 1 points with 2 options, 1 of them correct
    And the test "<title>" was withdrawn by moderation
    When I update my test "<title>" with '{"status": "<target>"}'
    Then The response code is 403
    And My test "<title>" has stored status "WITHDRAWN"

    Examples:
      | role    | title                  | target    |
      | STUDENT | Student restore draft  | DRAFT     |
      | STUDENT | Student restore public | PUBLISHED |
      | ADMIN   | Admin restore draft    | DRAFT     |
      | ADMIN   | Admin restore public   | PUBLISHED |

  Scenario: The author sees submitted regular attempts even after a withdrawal
    Given I sign in as a custom test author with role "STUDENT"
    And these tests are available for the My tests list
      | title           | owner  | type     | status    | public |
      | Draft quiz      | author | CUSTOM   | DRAFT     | false  |
      | Moderated quiz  | author | CUSTOM   | WITHDRAWN | true   |
      | Official quiz   | author | OFFICIAL | PUBLISHED | true   |
      | Another quiz    | other  | CUSTOM   | PUBLISHED | true   |
    And the following attempts are stored for "Moderated quiz"
      | type       | status      |
      | REGULAR    | SUBMITTED   |
      | REGULAR    | IN_PROGRESS |
      | REGULAR    | ABANDONED   |
      | VALIDATION | SUBMITTED   |
    When I open the My tests HAL summary
    Then The response code is 200
    And My tests has 2 matching tests
    And My tests summaries contain exactly these tests and submitted attempt counts
      | title          | attempts |
      | Draft quiz     | 0        |
      | Moderated quiz | 1        |
