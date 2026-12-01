@us-est-02
Feature: Confirm test submission
  Scenario Outline: Answers remain editable before confirmation
    Given a published official attempt test
    And a <role> starts a confirmation attempt with one answer
    Then the confirmation attempt has one answered and one unanswered question
    And the saved confirmation answer can be changed
    Examples:
      | role    |
      | student |
      | admin   |

  Scenario Outline: Confirmation grades and locks the attempt
    Given a published official attempt test
    And a <role> starts a confirmation attempt with one answer
    When the confirmation attempt is submitted
    Then the confirmation attempt is graded and locked
    Examples:
      | role    |
      | student |
      | admin   |

  Scenario Outline: Repeated confirmation returns the same result
    Given a published official attempt test
    And a <role> starts a confirmation attempt with one answer
    When the confirmation attempt is submitted
    And the confirmation request is repeated
    Then both confirmations return the same graded attempt
    Examples:
      | role    |
      | student |
      | admin   |

  Scenario Outline: Concurrent confirmations produce one result
    Given a published official attempt test
    And a <role> starts a confirmation attempt with one answer
    When two confirmation requests are sent concurrently
    Then both confirmations return the same graded attempt
    Examples:
      | role    |
      | student |
      | admin   |
