@US-ADM-35
Feature: Audit actions supplied by other administrative stories
  # Enable each scenario when its administrative operation is available in this API.

  @US-ADM-17
  Scenario: Applying a correction audits the affected test and the correction reason
    Given an administrator has previewed a correction of an official test
    When the administrator applies the correction with reason "Incorrect answer key"
    Then the audit log records the administrator, the correction, the official test and the date
    And the audit reason is "Incorrect answer key"

  @US-ADM-18
  Scenario: Closing a leaderboard period is audited
    Given an administrator has confirmed the closure of the current leaderboard period
    When the administrator closes the period
    Then the audit log records the administrator, the closure, the closed period, the date and the reason
