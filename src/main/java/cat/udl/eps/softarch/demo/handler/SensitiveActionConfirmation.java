package cat.udl.eps.softarch.demo.handler;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class SensitiveActionConfirmation {
    private SensitiveActionConfirmation() {}

    static void require(HttpServletRequest request) {
        if (!"true".equals(singleParameter(request, "confirmed"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explicit confirmation is required");
        }
    }

    static void require(HttpServletRequest request, String warning) {
        if (!"true".equals(singleParameter(request, "confirmed"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, warning);
        }
    }

    static void requireSubjectName(HttpServletRequest request, String name) {
        require(request);
        if (name == null || !name.equals(singleParameter(request, "confirmation"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The confirmation must match the subject name");
        }
    }

    private static String singleParameter(HttpServletRequest request, String name) {
        String[] values = request.getParameterValues(name);
        return values != null && values.length == 1 ? values[0] : null;
    }
}
