package cat.udl.eps.softarch.demo.domain;

import org.springframework.hateoas.EntityModel;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

public class ModerationReasonSerializer extends ValueSerializer<String> {

    @Override
    public void serialize(String reason, JsonGenerator generator, SerializationContext context) {
        Object current = generator.currentValue();
        Object resource = current instanceof EntityModel<?> model ? model.getContent() : current;
        if (resource instanceof Test test && PrivateProfileFieldSerializer.canSeePrivateFields(test.getAuthor())) {
            generator.writeString(reason);
        } else {
            generator.writeNull();
        }
    }
}
