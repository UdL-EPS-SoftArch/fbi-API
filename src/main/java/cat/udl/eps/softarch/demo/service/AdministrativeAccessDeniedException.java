package cat.udl.eps.softarch.demo.service;

import org.springframework.security.access.AccessDeniedException;

/** Identifies a role denial when a shared route's operation is selected by its payload. */
public class AdministrativeAccessDeniedException extends AccessDeniedException {
    public AdministrativeAccessDeniedException(String message) {
        super(message);
    }
}
