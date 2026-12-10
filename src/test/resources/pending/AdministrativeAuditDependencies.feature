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

  @US-ADM-33
  Scenario: Suspending an account audits the suspension reason
    Given an administrator can suspend a student account
    When the administrator confirms the suspension with reason "Administrative decision"
    Then the audit log records the administrator, the suspension, the affected account and the date
    And the audit reason is "Administrative decision"

  @US-ADM-33
  Scenario: Reactivating an account is audited
    Given an administrator can reactivate a suspended student account
    When the administrator confirms the reactivation
    Then the audit log records the administrator, the reactivation, the affected account, the date and the reason

  @US-ADM-34
  Scenario Outline: An administrator role change is audited
    Given an administrator can "<operation>" another account's administrator role
    When the administrator confirms the "<operation>" operation
    Then the audit log records the administrator, the role change, the affected account, the date and the reason

    Examples:
      | operation |
      | grant     |
      | revoke    |
