@US-EST-41
Feature: Manage the visibility of my earned badges
  In order to control which achievements others can see
  As a student
  I want to show or hide each earned badge on my public profile

  Background:
    Given There is a registered user with username "badge-owner" and password "password" and email "badge-owner@sample.app"
    And There is a registered user with username "badge-onlooker" and password "password" and email "badge-onlooker@sample.app"
    And "badge-owner" earned the badge "Owner finisher" with icon "/icons/finisher.png" on "2026-12-01"
    And "badge-owner" earned the badge "Owner perfect score" with icon "/icons/perfect.png" on "2026-12-10"

  Scenario: Newly earned badges are shown by default
    Given I login as "badge-owner" with password "password"
    When I open my badges
    Then my badges in order are
      | badge               | visible |
      | Owner perfect score | true    |
      | Owner finisher      | true    |

  Scenario: A hidden badge leaves my public profile but stays in my badges, marked as hidden
    Given I login as "badge-owner" with password "password"
    When I hide my badge "Owner perfect score"
    Then The response code is 200
    When I open the public profile of "badge-owner"
    Then the only badge shown on the public profile is "Owner finisher"
    When I open my badges
    Then my badges in order are
      | badge               | visible |
      | Owner perfect score | false   |
      | Owner finisher      | true    |

  Scenario: A badge shown again returns to my public profile
    Given I login as "badge-owner" with password "password"
    And I hide my badge "Owner finisher"
    And I hide my badge "Owner perfect score"
    When I show my badge "Owner finisher"
    Then The response code is 200
    And I'm not logged in
    When I open the public profile of "badge-owner"
    Then the only badge shown on the public profile is "Owner finisher"

  Scenario: Another user cannot change the visibility of my badge
    Given I login as "badge-onlooker" with password "password"
    When I try to hide the badge "Owner finisher" of "badge-owner"
    Then The response code is 403

  Scenario: With a private profile no badge is shown to others
    Given "badge-owner" makes their public profile private
    And I login as "badge-onlooker" with password "password"
    When I open the public profile of "badge-owner"
    Then the public profile shows no badges
    When I list the earned badges of "badge-owner"
    Then the earned badge list is empty
    Given I login as "badge-owner" with password "password"
    When I open my badges
    Then my badges in order are
      | badge               | visible |
      | Owner perfect score | true    |
      | Owner finisher      | true    |
