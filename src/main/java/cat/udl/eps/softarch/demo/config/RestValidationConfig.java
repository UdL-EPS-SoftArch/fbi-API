package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.domain.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.rest.core.event.ValidatingRepositoryEventListener;
import org.springframework.data.rest.webmvc.config.RepositoryRestConfigurer;
import org.springframework.validation.Validator;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@Configuration
public class RestValidationConfig implements RepositoryRestConfigurer {

    @Bean
    @Primary
    LocalValidatorFactoryBean validator() {
        return new LocalValidatorFactoryBean();
    }

    @Override
    public void configureValidatingRepositoryEventListener(
        ValidatingRepositoryEventListener validatingListener) {
        Validator repositoryValidator = Validator.forInstanceOf(Object.class, (entity, errors) -> {
            // TestEventHandler runs the checklist before Bean Validation on published candidates.
            if (!(entity instanceof Test test && test.getStatus() == Test.Status.PUBLISHED)) {
                validator().validate(entity, errors);
            }
        });
        validatingListener.addValidator("beforeCreate", repositoryValidator);
        validatingListener.addValidator("beforeSave", repositoryValidator);
    }
}
