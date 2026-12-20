@US-ADM-19
Feature: View tests created by students
  In order to monitor the content shared on the platform
  As an administrator
  I want to list the published and withdrawn custom tests with their author, visibility and open reports

  Scenario: The moderation list shows custom tests, never drafts, and can be sorted by open reports
    Given There is a registered user with username "reporter" and password "password" and email "reporter@sample.app"
    And There is a registered user with username "reporter2" and password "password" and email "reporter2@sample.app"
    And There is a registered user with username "author" and password "password" and email "author@sample.app"
    And "author" has a published custom test "Quiet test" with a question "Quiet question?"
    And "author" has a published custom test "Popular test" with a question "Popular question?"
    And "author" has a private published and a withdrawn custom test "Private test" and "Withdrawn test"
    And "author" has a draft custom test "Hidden draft"
    And I login as "reporter" with password "password"
    And I report the test "Popular test" with reason "INCORRECT" and description "Wrong key"
    And I report the test "Quiet test" with reason "OTHER" and description "Typo"
    And I login as "reporter2" with password "password"
    And I report the test "Popular test" with reason "DUPLICATED" and description "Copy"
    When I login as "admin" with password "password"
    And I list the custom tests for moderation
    Then The response code is 200
    And The moderation list has the tests "Popular test, Private test, Quiet test, Withdrawn test"
    And The moderation entry "Private test" shows author "author", visibility "private", status "PUBLISHED" and 0 open reports
    And The moderation entry "Withdrawn test" shows author "author", visibility "private", status "WITHDRAWN" and 0 open reports
    And The moderation entry "Popular test" shows author "author", visibility "public", status "PUBLISHED" and 2 open reports
    When I list the custom tests for moderation sorted by open reports
    Then The moderation list starts with "Popular test:2, Quiet test:1"
    When I open the questions of the test "Popular test"
    Then The response code is 200
    And The questions listed include "Popular question?"
    Given I login as "reporter" with password "password"
    When I list the custom tests for moderation
    Then The response code is 403
