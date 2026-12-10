@US-ADM-18 @US-ADM-17
Feature: A correction in progress blocks closing a leaderboard period
  # Enable when US-ADM-17 exposes an in-progress correction through the API.

  Scenario: A confirmed closure is rejected while a correction is in progress
    Given I remember the current leaderboard period
    And a leaderboard correction is in progress
    And I login as "admin" with password "password"
    When I close the remembered leaderboard period with confirmation "CLOSE"
    Then The response code is 409
    And the remembered leaderboard period is still active
