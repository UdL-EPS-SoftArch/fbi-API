package cat.udl.eps.softarch.demo.domain;

import org.springframework.hateoas.EntityModel;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/** An attempt on a withdrawn test never counts, whatever was recorded when it was submitted. */
public class CountsForLeaderboardSerializer extends ValueSerializer<Boolean> {

    @Override
    public void serialize(Boolean counts, JsonGenerator generator, SerializationContext context) {
        Object current = generator.currentValue();
        Object resource = current instanceof EntityModel<?> model ? model.getContent() : current;
        boolean withdrawn = resource instanceof TestAttempt attempt && attempt.isWithdrawn();
        generator.writeBoolean(!withdrawn && Boolean.TRUE.equals(counts));
    }
}
