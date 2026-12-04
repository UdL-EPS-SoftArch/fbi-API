package cat.udl.eps.softarch.demo.steps;

import cat.udl.eps.softarch.demo.domain.User;
import cat.udl.eps.softarch.demo.repository.UserRepository;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.MediaType;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

public class EditProfileStepDefs {
    private static final String EMAIL = "profile-editor@sample.app";
    private static final String PASSWORD = "password";
    private static final String ORIGINAL_AVATAR = "https://example.org/original-avatar.png";
    private static final int AVATAR_LIMIT_BYTES = 2 * 1024 * 1024;
    private static final String PNG = "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAFklEQVR42mNUrz/"
            + "JwMDAxMDAwMDAAAAQvAFz1exZ9gAAAABJRU5ErkJggg==";
    private static final String JPEG = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIs"
            + "IxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/2wBDAQkJCQwLDBgNDRgyIRwhMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIy"
            + "MjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjL/wAARCAACAAIDASIAAhEBAxEB/8QAFQABAQAAAAAAAAAAAAAAAAAA"
            + "AAX/xAAUEAEAAAAAAAAAAAAAAAAAAAAA/8QAFAEBAAAAAAAAAAAAAAAAAAAABv/EABQRAQAAAAAAAAAAAAAAAAAA"
            + "AAD/2gAMAwEAAhEDEQA/AJgBcJv/2Q==";
    private static final String WEBP = "UklGRjwAAABXRUJQVlA4IDAAAADwAQCdASoCAAIAAUAmJaACdLoB+AAETAAA/"
            + "upl//0mzxNnibPhFf+fmd24v5zAAAA=";
    private static final String GIF = "R0lGODdhAgACAIEAACd/yQAAAAAAAAAAACwAAAAAAgACAAAIBgABCAQQEAA7";

    private final StepDefs steps;
    private final AuthenticationStepDefs authentication;
    private final UserRepository users;
    private String profileUri;

    public EditProfileStepDefs(StepDefs steps, AuthenticationStepDefs authentication, UserRepository users) {
        this.steps = steps;
        this.authentication = authentication;
        this.users = users;
    }

    @Given("my editable profile belongs to a {string}")
    public void createEditableProfile(String role) {
        User user = new User();
        user.setUsername("profile-editor");
        user.setEmail(EMAIL);
        user.setRole(User.Role.valueOf(role));
        user.setPassword(PASSWORD);
        user.encodePassword();
        user.setFullName("Original Profile Name");
        user.setProfilePicture(ORIGINAL_AVATAR);
        profileUri = users.save(user).getUri();
        authentication.iLoginAsWithPassword(EMAIL, PASSWORD);
    }

    @When("I save my name, public name, short bio and {string} avatar")
    public void saveAllFields(String avatar) throws Exception {
        submitProfileChanges(steps.mapper.writeValueAsString(Map.of(
                "fullName", "Updated Profile Name",
                "username", "profile-editor-updated",
                "bio", "I enjoy practising tests.",
                "profilePicture", avatarValue(avatar))));
    }

    @When("I save the {string} avatar")
    public void saveAvatar(String avatar) throws Exception {
        submitProfileChanges(steps.mapper.writeValueAsString(Map.of("profilePicture", avatarValue(avatar))));
    }

    @When("I submit these profile changes:")
    public void submitProfileChanges(String json) throws Exception {
        submitProfileChanges(MediaType.APPLICATION_JSON, json);
    }

    @When("I submit these JSON Patch operations on my profile:")
    public void submitProfilePatchOperations(String json) throws Exception {
        submitProfileChanges(MediaType.valueOf("application/json-patch+json"), json);
    }

    private void submitProfileChanges(MediaType contentType, String json) throws Exception {
        steps.result = steps.mockMvc.perform(patch(profileUri)
                .contentType(contentType)
                .accept(MediaType.APPLICATION_JSON)
                .content(json)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @When("I reload my editable profile")
    public void reloadProfile() throws Exception {
        steps.result = steps.mockMvc.perform(get(profileUri)
                .accept(MediaType.APPLICATION_JSON)
                .with(AuthenticationStepDefs.authenticate()));
    }

    @Then("my profile shows the {string} avatar")
    public void profileShowsAvatar(String avatar) {
        var profile = steps.mapper.readTree(steps.result.andReturn().getResponse().getContentAsByteArray());
        assertTrue(avatarValue(avatar).equals(profile.path("profilePicture").asString()),
                () -> "The saved profilePicture does not match the " + avatar + " avatar");
    }

    @After("@US-EST-30")
    public void cleanUpProfiles() {
        users.findByEmail(EMAIL).ifPresent(users::delete);
        users.findByEmail("profile-name-in-use@sample.app").ifPresent(users::delete);
    }

    private static String avatarValue(String avatar) {
        return switch (avatar) {
            case "original" -> ORIGINAL_AVATAR;
            case "png" -> "data:image/png;base64," + PNG;
            case "jpeg" -> "data:image/jpeg;base64," + JPEG;
            case "webp" -> "data:image/webp;base64," + WEBP;
            case "gif" -> "data:image/gif;base64," + GIF;
            case "gif as png" -> "data:image/png;base64," + GIF;
            case "png at 2 MB" -> pngAvatarOfSize(AVATAR_LIMIT_BYTES);
            case "png over 2 MB" -> pngAvatarOfSize(AVATAR_LIMIT_BYTES + 1);
            default -> throw new IllegalArgumentException("Unknown avatar fixture: " + avatar);
        };
    }

    private static String pngAvatarOfSize(int size) {
        byte[] image = Base64.getDecoder().decode(PNG);
        // Write a valid PNG text chunk before IEND so the image still decodes at either size.
        int iendOffset = image.length - 12;
        int textLength = size - image.length - 12;
        ByteBuffer png = ByteBuffer.allocate(size);
        png.put(image, 0, iendOffset).putInt(textLength);
        int chunkTypeOffset = png.position();
        png.put("tEXtComment\0".getBytes(StandardCharsets.US_ASCII));
        int crcOffset = chunkTypeOffset + 4 + textLength;
        Arrays.fill(png.array(), png.position(), crcOffset, (byte) 'a');
        CRC32 crc = new CRC32();
        crc.update(png.array(), chunkTypeOffset, 4 + textLength);
        png.position(crcOffset);
        png.putInt((int) crc.getValue()).put(image, iendOffset, 12);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png.array());
    }
}
