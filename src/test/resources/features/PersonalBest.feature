@US-EST-35
Feature: View my personal best and attempt count
  As an authenticated user (student or administrator)
  I want to see my highest submitted score and the number of attempts for each test
  So that I can understand my progress without confusing individual tries with leaderboard scores

  Background:
    Given There is a registered user with username "student" and password "password" and email "student@sample.app"
    And There is a registered user with username "another" and password "password" and email "another@sample.app"
    And There is a subject named "Progress SQL"
    And there is a published official test "Official SQL exam" in subject "Progress SQL"
    And there is a published custom test "SQL practice" by "student" in subject "Progress SQL"

  Scenario: Only my submitted attempts are counted, with my best score per test
    Given the student "student" submitted "Official SQL exam" with scores 6, 9, 7
    And the student "student" submitted "SQL practice" with scores 4
    And the student "student" has an attempt in progress on "Official SQL exam"
    And the student "student" has an abandoned attempt on "Official SQL exam"
    And the student "student" previewed "SQL practice"
    And the student "another" submitted "Official SQL exam" with scores 10
    And I login as "student" with password "password"
    When I request my progress
    Then The response code is 200
    And my progress contains exactly
      | test              | type     | attempts | best | leaderboard | competitive |
      | Official SQL exam | OFFICIAL | 3        | 9    | 6           | true        |
      | SQL practice      | CUSTOM   | 1        | 4    |             | false       |

  Scenario: The test detail page shows my progress on that test only
    Given the student "student" submitted "Official SQL exam" with scores 6, 9
    And the student "student" submitted "SQL practice" with scores 4
    And I login as "student" with password "password"
    When I request my progress on "Official SQL exam"
    Then The response code is 200
    And my progress contains exactly
      | test              | type     | attempts | best | leaderboard | competitive |
      | Official SQL exam | OFFICIAL | 2        | 9    | 6           | true        |

  Scenario: An administrator sees their results labelled as not competitive
    Given the administrator "admin" submitted "Official SQL exam" with scores 8
    And I login as "admin" with password "password"
    When I request my progress
    Then The response code is 200
    And my progress contains exactly
      | test              | type     | attempts | best | leaderboard | competitive |
      | Official SQL exam | OFFICIAL | 1        | 8    |             | false       |

  Scenario: A user without submitted attempts has an empty progress
    Given I login as "student" with password "password"
    When I request my progress
    Then The response code is 200
    And my progress is empty

  Scenario: My progress requires authentication
    Given I'm not logged in
    When I request my progress
    Then The response code is 401
