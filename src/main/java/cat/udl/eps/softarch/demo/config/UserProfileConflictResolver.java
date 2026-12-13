package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.handler.UserEventHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.SQLException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

@Component
@Order(-1)
public class UserProfileConflictResolver implements HandlerExceptionResolver {
    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                         Object handler, Exception exception) {
        if (!UserProfileWriteFilter.isProfileWrite(request) || !(exception instanceof DataIntegrityViolationException)
                || !(NestedExceptionUtils.getMostSpecificCause(exception) instanceof SQLException sql)
                || !"23505".equals(sql.getSQLState())) {
            return null;
        }
        // Email and ID are fixed during profile updates, so the unique key in conflict is the username.
        // Rely on the database to enforce it even when two users claim the same name concurrently.
        try {
            UserProfileWriteFilter.writeError(response, HttpStatus.CONFLICT, UserEventHandler.PUBLIC_NAME_TAKEN);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return new ModelAndView();
    }
}
