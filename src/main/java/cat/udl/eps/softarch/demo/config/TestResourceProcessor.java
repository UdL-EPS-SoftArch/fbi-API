package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.server.RepresentationModelProcessor;
import org.springframework.stereotype.Component;

/** Advertises links for publication validation and custom-test editing. */
@Component
public class TestResourceProcessor implements RepresentationModelProcessor<EntityModel<Test>> {
    @Override
    public EntityModel<Test> process(EntityModel<Test> model) {
        Object content = model.getContent();
        model.getLink("self").ifPresent(self -> {
            model.add(Link.of(self.getHref() + "/publicationCheck", "publicationCheck"));
            if (content instanceof Test test && test.getTestType() == Test.TestType.CUSTOM) {
                model.add(Link.of(self.getHref() + "/customTestEdit", "customTestEdit"));
            }
        });
        return model;
    }
}
