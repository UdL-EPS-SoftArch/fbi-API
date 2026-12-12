package cat.udl.eps.softarch.demo.domain;

import org.springframework.hateoas.EntityModel;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/** Exposes the current eligibility of the attempt, including permanent practice classification. */
public class CountsForLeaderboardSerializer extends ValueSerializer<Boolean> {

    @Override
    public void serialize(Boolean counts, JsonGenerator generator, SerializationContext context) {
        Object current = generator.currentValue();
        Object resource = current instanceof EntityModel<?> model ? model.getContent() : current;
        generator.writeBoolean(resource instanceof TestAttempt attempt
                ? attempt.contributesToLeaderboard() : Boolean.TRUE.equals(counts));
    }
}
