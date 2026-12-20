@US-ADM-11
Feature: Delete an official test
  In order to remove incorrect, obsolete or unnecessary content
  As an administrator
  I want to delete an official test that no student has attempted

  # The audit entry of the deletion is also covered by AdministrativeAuditFollowUp.feature
  Scenario: An official test is deleted only when confirmed and not attempted by students
    Given There is a subject named "Official deletion subject"
    And I login as "admin" with password "password"
    And I have a draft "OFFICIAL" test "Taken official exam" in subject "Official deletion subject"
    And A student has submitted the test "Taken official exam"
    When I delete the official test "Taken official exam" with confirmation "true"
    Then The response code is 409
    And The error message is "This test cannot be deleted because it has 1 attempt; withdraw it instead"
    Given I have a draft "OFFICIAL" test "Obsolete official exam" in subject "Official deletion subject"
    And I add a question to test "Obsolete official exam" worth 5 points with 2 options, 1 of them correct
    And The administrator has validated the test "Obsolete official exam" by taking it
    And the audit target is test "Obsolete official exam"
    When I delete the official test "Obsolete official exam" with confirmation "false"
    Then The response code is 400
    And The test "Obsolete official exam" still exists
    When I delete the official test "Obsolete official exam" with confirmation "true"
    Then The response code is 204
    And The official test "Obsolete official exam" is gone with its validation attempts
    When I read the audit log
    Then the audit log records "TEST_DELETED" by "admin" for that target
