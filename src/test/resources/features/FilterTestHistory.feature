@us-est-25
Feature: Filter my test history
  As a student
  I want to filter my test history by subject, submission date and type
  So that I can find the results I want to review

  Background:
    Given a student has submitted attempts across subjects, dates and test types

  Scenario: Filter by subject
    When the student filters their test history with
      | subject | Architecture |
    Then The response code is 200
    And the test history contains exactly these test titles in order
      | Later official exam     |
      | Follow-up official exam |
      | Architecture practice   |
      | Official exam           |
      | Earlier official exam   |

  Scenario: Filter by submission date, including both boundaries
    When the student filters their test history with
      | from | 2025-03-01T10:00:00Z |
      | to   | 2025-03-03T11:00:00Z |
    Then The response code is 200
    And the test history contains exactly these test titles in order
      | Follow-up official exam |
      | Practice quiz           |
      | Databases official exam |
      | Architecture practice   |
      | Official exam           |

  Scenario: Filter for official tests
    When the student filters their test history with
      | type | OFFICIAL |
    Then The response code is 200
    And the test history contains exactly these test titles in order
      | Later official exam     |
      | Follow-up official exam |
      | Databases official exam |
      | Official exam           |
      | Earlier official exam   |

  Scenario: Filter for practice tests
    When the student filters their test history with
      | type | PRACTICE |
    Then The response code is 200
    And the test history contains exactly these test titles in order
      | Practice quiz          |
      | Architecture practice |

  Scenario: Combine all filters before paginating
    Given another student has submitted the official exam
    When the student filters their test history with
      | subject | Architecture        |
      | from    | 2025-03-01T10:00:00Z |
      | to      | 2025-03-03T11:00:00Z |
      | type    | OFFICIAL            |
      | page    | 0                   |
      | size    | 1                   |
    Then The response code is 200
    And the first test history page contains only "Follow-up official exam" out of 2 results

  Scenario: No attempts match the selected filters
    When the student filters their test history with
      | subject | Databases           |
      | from    | 2025-03-01T10:00:00Z |
      | to      | 2025-03-02T11:00:00Z |
      | type    | PRACTICE            |
    Then The response code is 200
    And my test history has no results

  Scenario: Omitting the filters restores the complete history
    When the student filters their test history with
      | subject | Databases |
      | type    | PRACTICE  |
    Then The response code is 200
    When the student opens their test history
    Then The response code is 200
    And the test history contains exactly these test titles in order
      | Later official exam     |
      | Follow-up official exam |
      | Practice quiz           |
      | Databases official exam |
      | Architecture practice   |
      | Official exam           |
      | Earlier official exam   |
