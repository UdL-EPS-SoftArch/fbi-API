@US-EST-13
Feature: Publish my own custom test
  In order to share practice content with the community
  As the author of a custom test
  I want to publish my test when it meets the publication requirements

  # The requirements themselves (PublicationRequirements.feature) and republishing after a
  # moderation withdrawal (MyTestStatus.feature) are covered elsewhere
  Scenario: A custom test is published only when ready, and shows its author in the catalog
    Given There is a subject named "Databases"
    And I login as "demo" with password "password"
    And I have a draft "CUSTOM" test "Community joins quiz" in subject "Databases"
    When I publish the test "Community joins quiz" with public visibility "true"
    Then The response code is 400
    And The publication check is not publishable
    And The test "Community joins quiz" has status "DRAFT"
    Given The test "Community joins quiz" meets the minimum with two and six option questions and a zero-point question
    When I publish the test "Community joins quiz" with public visibility "true"
    Then The response code is 200
    And The test "Community joins quiz" has status "PUBLISHED"
    And Searching the catalog for "Community joins quiz" shows it as written by "demo"
