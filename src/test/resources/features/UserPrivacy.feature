Feature: User privacy
  In order to protect personal data
  As a registered user
  I want my private profile fields and account to be protected from other users

  Background:
    Given There is a registered user with username "alice" and password "password" and email "alice@sample.app"

  Scenario: Another student cannot see private profile fields
    Given I login as "demo" with password "password"
    When I retrieve the profile of user "alice"
    Then The response code is 200
    And The profile field "username" is "alice"
    And The profile field "email" is hidden
    And The profile field "role" is hidden

  Scenario: The owner and administrators can see private profile fields
    Given I login as "admin" with password "password"
    When I retrieve the profile of user "alice"
    Then The response code is 200
    And The profile field "email" is "alice@sample.app"

  Scenario: Visitors cannot obtain emails through the user search
    Given I'm not logged in
    When I search users whose username contains "alice"
    Then The response code is 200
    And The user search returns 1 users without visible emails

  Scenario: Administrators are not discoverable by students
    Given I login as "demo" with password "password"
    When I search users whose username contains "admin"
    Then The user search returns 0 users without visible emails

  Scenario: The user resource does not support direct account deletion
    Given I login as "demo" with password "password"
    When I delete the user "alice"
    Then The response code is 405
    And The user "alice" still exists

  @US-EST-31
  Scenario Outline: Profile reads respect <publication> when viewed by <viewer>
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student authored a public exam
    And the privacy acceptance exam has attempts and answers from three accounts
    And the privacy acceptance viewer is "owner"
    When the owner sets the profile publication to "<publication>"
    Given the privacy acceptance viewer is "<viewer>"
    Then the profile reads enforce these privacy settings
      | route          | visitor | signed-in | name   | email   | avatar   |
      | public profile | 200     | 200       | <name> | <email> | <avatar> |
      | user detail    | 200     | 200       | <name> | <email> | <avatar> |
      | user collection | 401    | 200       | <name> | <email> | <avatar> |
      | exact search   | 401     | 200       | <name> | <email> | <avatar> |
      | partial search | 200     | 200       | <name> | <email> | <avatar> |
      | test author    | 401     | 200       | <name> | <email> | <avatar> |

    Examples:
      | viewer  | publication                           | name   | email  | avatar |
      | visitor | defaults                              | hidden | hidden | shown  |
      | owner   | defaults                              | hidden | hidden | shown  |
      | demo    | defaults                              | hidden | hidden | shown  |
      | admin   | defaults                              | hidden | hidden | shown  |
      | visitor | name only                             | shown  | hidden | shown  |
      | owner   | name only                             | shown  | hidden | shown  |
      | demo    | name only                             | shown  | hidden | shown  |
      | admin   | name only                             | shown  | hidden | shown  |
      | visitor | email only                            | hidden | shown  | shown  |
      | owner   | email only                            | hidden | shown  | shown  |
      | demo    | email only                            | hidden | shown  | shown  |
      | admin   | email only                            | hidden | shown  | shown  |
      | visitor | revoked                               | hidden | hidden | shown  |
      | owner   | revoked                               | hidden | hidden | shown  |
      | demo    | revoked                               | hidden | hidden | shown  |
      | admin   | revoked                               | hidden | hidden | shown  |
      | visitor | private with both details opted in    | hidden | hidden | hidden |
      | owner   | private with both details opted in    | hidden | hidden | hidden |
      | demo    | private with both details opted in    | hidden | hidden | hidden |
      | admin   | private with both details opted in    | hidden | hidden | hidden |

  @US-EST-31
  Scenario Outline: Earned badge publication and revocation for <viewer>
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student has an earned badge hidden by default
    And the privacy acceptance viewer is "owner"
    When the owner changes the earned badge visibility to true
    Then The response code is 200
    Given the privacy acceptance viewer is "<viewer>"
    Then the badge responses use visibility true on the public profile and obey authentication
    Given the privacy acceptance viewer is "owner"
    When the owner changes the earned badge visibility to false
    Then The response code is 200
    Given the privacy acceptance viewer is "<viewer>"
    Then the badge responses use visibility false on the public profile and obey authentication

    Examples:
      | viewer  |
      | visitor |
      | owner   |
      | demo    |
      | admin   |

  @US-EST-31
  Scenario Outline: Leaderboard anonymity changes the display name for <viewer>
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student has global and subject rankings
    And the privacy acceptance viewer is "owner"
    When I set "anonymousInLeaderboards" to true for the profile of "privacy-acceptance-student"
    Then The response code is 200
    Given the privacy acceptance viewer is "<viewer>"
    Then the public leaderboard responses preserve my position and score with display name "<anonymous name>"
    Given the privacy acceptance viewer is "owner"
    When I set "anonymousInLeaderboards" to false for the profile of "privacy-acceptance-student"
    Then The response code is 200
    Given the privacy acceptance viewer is "<viewer>"
    Then the public leaderboard responses preserve my position and score with display name "privacy-acceptance-student"

    Examples:
      | viewer  | anonymous name             |
      | visitor | Anonymous student          |
      | owner   | privacy-acceptance-student |
      | demo    | Anonymous student          |
      | admin   | Anonymous student          |

  @US-EST-31
  Scenario Outline: <viewer> requests a specific <state> attempt and its related records
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student authored a public exam
    And the privacy acceptance exam has attempts and answers from three accounts
    And the privacy acceptance viewer is "<viewer>"
    Then the targeted <state> attempt reads return these statuses
      | route              | owner           | visitor | demo | admin           |
      | attempt            | 200             | 401     | 403  | 200             |
      | attempt headers    | 204             | 401     | 403  | 204             |
      | review             | <review status> | 401     | 403  | <review status> |
      | attempt user       | 200             | 401     | 403  | 200             |
      | attempt test       | 200             | 401     | 403  | 200             |
      | answer             | 200             | 401     | 403  | 200             |
      | answer headers     | 204             | 401     | 403  | 204             |
      | answer attempt     | 200             | 401     | 403  | 200             |
      | answer question    | 200             | 401     | 403  | 200             |
      | selected option    | 200             | 401     | 403  | 200             |
      | attempts by user   | 200             | 401     | 403  | 200             |
      | answers by attempt | 200             | 401     | 403  | 200             |
      | absolute answer URI | 200            | 401     | 403  | 200             |
      | history            | 200             | 401     | 403  | 403             |

    Examples:
      | viewer  | state        | review status |
      | visitor | SUBMITTED    | 200          |
      | owner   | SUBMITTED    | 200          |
      | demo    | SUBMITTED    | 200          |
      | admin   | SUBMITTED    | 200          |
      | visitor | IN_PROGRESS  | 409          |
      | owner   | IN_PROGRESS  | 409          |
      | demo    | IN_PROGRESS  | 409          |
      | admin   | IN_PROGRESS  | 409          |
      | admin   | admin-owned  | 200          |
      | demo    | admin-owned  | 200          |

  @US-EST-31
  Scenario Outline: An authenticated student receives 404 for a missing academic resource
    Given I login as "demo" with password "password"
    When I request the home resource "<path>"
    Then The response code is 404

    Examples:
      | path                                     |
      | /testAttempts/9223372036854775807         |
      | /testAttempts/9223372036854775807/review  |
      | /answerAttempts/9223372036854775807       |

  @US-EST-31
  Scenario Outline: Academic collections for <viewer> respect the viewer's permissions
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student authored a public exam
    And the privacy acceptance exam has attempts and answers from three accounts
    And the privacy acceptance viewer is "<viewer>"
    Then each academic listing follows the viewer's access permissions for the exam

    Examples:
      | viewer  |
      | visitor |
      | owner   |
      | demo    |
      | admin   |

  @US-EST-31
  Scenario Outline: Public representations contain public content without leaking private data to <viewer>
    Given There is a registered user with username "privacy-acceptance-student" and password "password" and email "privacy-acceptance-student@sample.app"
    And the privacy acceptance profile has identifiable personal data
    And the privacy acceptance student authored a public exam
    And the privacy acceptance exam has attempts and answers from three accounts
    And the privacy acceptance student has an earned badge hidden by default
    And the privacy acceptance viewer is "<viewer>"
    Then these public responses preserve their public content without personal data or academic records
      | route                      | field    | value                      |
      | public profile             | username | privacy-acceptance-student |
      | test detail                | title    | Privacy acceptance exam    |
      | test detail projection     | title    | Privacy acceptance exam    |
      | test collection            | title    | Privacy acceptance exam    |
      | tests by author            | title    | Privacy acceptance exam    |
      | tests by subject           | title    | Privacy acceptance exam    |
      | published tests by subject | title    | Privacy acceptance exam    |
      | tests by title             | title    | Privacy acceptance exam    |
      | catalog                    | title    | Privacy acceptance exam    |
      | popular catalog            | title    | Privacy acceptance exam    |
      | featured tests             | title    | Privacy acceptance exam    |

    Examples:
      | viewer  |
      | visitor |
      | owner   |
      | demo    |
      | admin   |
