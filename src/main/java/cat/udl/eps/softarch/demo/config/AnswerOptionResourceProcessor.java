package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.AnswerOption;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.server.RepresentationModelProcessor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Component
public class AnswerOptionResourceProcessor implements RepresentationModelProcessor<EntityModel<AnswerOption>> {
    @Override
    public EntityModel<AnswerOption> process(EntityModel<AnswerOption> model) {
        AnswerOption option = model.getContent();
        if (option != null && option.getOfficialEdit() != null && option.getOfficialEdit().correctionAvailable()) {
            String href = ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/leaderboard-corrections").build().toUriString();
            model.add(Link.of(href, "leaderboardCorrection"));
        }
        return model;
    }
}
