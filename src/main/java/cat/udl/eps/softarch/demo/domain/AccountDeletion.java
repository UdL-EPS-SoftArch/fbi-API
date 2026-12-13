package cat.udl.eps.softarch.demo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

/** Request of the logged-in user to delete their own account, confirmed with the password (US-EST-48). */
@Entity
public class AccountDeletion extends PasswordResetCommand {
    @Transient
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
