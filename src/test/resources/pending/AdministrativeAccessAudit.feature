@US-ADM-02 @US-ADM-35
Feature: Audit denied administrative access
  # Enable in the Cucumber suite when US-ADM-35 provides a way to read the persistent audit log.

  Scenario Outline: Denied administrative requests are recorded
    Given <actor>
    When I create a subject through the API
    Then The response code is <status>
    And the persistent audit log contains a denied attempt to "POST /subjects" by "<identity>"

    Examples:
      | actor                                     | status | identity  |
      | I login as "demo" with password "password" | 403    | demo      |
      | I'm not logged in                         | 401    | anonymous |
