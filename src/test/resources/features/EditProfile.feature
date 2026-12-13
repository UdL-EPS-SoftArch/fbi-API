@US-EST-30
Feature: Edit my profile
  As an authenticated student or administrator
  I want to edit the profile data the platform lets me change

  Scenario Outline: Students and administrators can edit and reload their own profiles
    Given my editable profile belongs to a "<role>"
    When I save my name, public name, short bio and "png" avatar
    Then The response code is 200
    When I reload my editable profile
    Then The response code is 200
    And The profile field "fullName" is "Updated Profile Name"
    And The profile field "username" is "profile-editor-updated"
    And The profile field "bio" is "I enjoy practising tests."
    And my profile shows the "png" avatar

    Examples:
      | role    |
      | STUDENT |
      | ADMIN   |

  Scenario: A partial edit keeps the other profile fields
    Given my editable profile belongs to a "STUDENT"
    When I save my name, public name, short bio and "png" avatar
    Then The response code is 200
    When I submit these profile changes:
      """
      {"fullName":"Second Profile Name"}
      """
    Then The response code is 200
    When I reload my editable profile
    Then The response code is 200
    And The profile field "fullName" is "Second Profile Name"
    And The profile field "username" is "profile-editor-updated"
    And The profile field "bio" is "I enjoy practising tests."
    And my profile shows the "png" avatar

  Scenario: A public name already in use causes the entire edit to be rejected
    Given my editable profile belongs to a "STUDENT"
    And There is a registered user with username "profile-name-in-use" and password "password" and email "profile-name-in-use@sample.app"
    When I submit these profile changes:
      """
      {"username":"profile-name-in-use","fullName":"Updated Profile Name"}
      """
    Then The response code is 409
    And The error message is "This public name is already taken, please choose another one"
    When I reload my editable profile
    Then The response code is 200
    And The profile field "username" is "profile-editor"
    And The profile field "fullName" is "Original Profile Name"

  Scenario Outline: A protected field causes the entire edit to be rejected
    Given my editable profile belongs to a "STUDENT"
    When I submit these profile changes:
      """
      {"<field>":<value>,"fullName":"Updated Profile Name"}
      """
    Then The response code is 400
    When I reload my editable profile
    Then The response code is 200
    And The profile field "fullName" is "Original Profile Name"
    And The profile field "role" is "STUDENT"

    Examples:
      | field   | value               |
      | role    | "ADMIN"             |
      | scores  | [100]               |
      | history | ["/testAttempts/1"] |
      | badges  | ["/badges/1"]       |

  Scenario: JSON Patch also rejects protected fields
    Given my editable profile belongs to a "STUDENT"
    When I submit these JSON Patch operations on my profile:
      """
      [
        {"op":"replace","path":"/fullName","value":"Updated Profile Name"},
        {"op":"replace","path":"/role","value":"ADMIN"}
      ]
      """
    Then The response code is 400
    When I reload my editable profile
    Then The response code is 200
    And The profile field "fullName" is "Original Profile Name"
    And The profile field "role" is "STUDENT"

  Scenario: Editing a profile cannot change the account email
    Given my editable profile belongs to a "STUDENT"
    When I submit these profile changes:
      """
      {"email":"new-profile-email@sample.app","fullName":"Updated Profile Name"}
      """
    Then The response code is 400
    When I reload my editable profile
    Then The response code is 200
    And The profile field "email" is "profile-editor@sample.app"
    And The profile field "fullName" is "Original Profile Name"

  Scenario Outline: An allowed avatar is saved and shown
    Given my editable profile belongs to a "STUDENT"
    When I save the "<avatar>" avatar
    Then The response code is 200
    When I reload my editable profile
    Then The response code is 200
    And my profile shows the "<avatar>" avatar

    Examples:
      | avatar      |
      | jpeg        |
      | png         |
      | webp        |
      | png at 2 MB |

  Scenario Outline: An invalid avatar leaves the current avatar in place
    Given my editable profile belongs to a "STUDENT"
    When I save the "<avatar>" avatar
    Then The response code is 400
    When I reload my editable profile
    Then The response code is 200
    And my profile shows the "original" avatar

    Examples:
      | avatar        |
      | png over 2 MB |
      | gif           |
      | gif as png    |
