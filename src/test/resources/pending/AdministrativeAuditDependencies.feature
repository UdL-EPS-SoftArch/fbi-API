@US-ADM-35
Feature: Audit actions supplied by other administrative stories
  # Enable each scenario when its administrative operation is available in this API.

  @US-ADM-17
  Scenario: Applying a correction audits the affected test and the correction reason
    Given an administrator has previewed a correction of an official test
    When the administrator applies the correction with reason "Incorrect answer key"
    Then the audit log records the administrator, the correction, the official test and the date
    And the audit reason is "Incorrect answer key"
