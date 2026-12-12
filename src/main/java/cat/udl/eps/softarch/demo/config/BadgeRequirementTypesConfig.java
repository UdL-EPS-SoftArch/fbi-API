package cat.udl.eps.softarch.demo.config;

import cat.udl.eps.softarch.demo.service.BadgeService.RequirementType;
import java.util.Arrays;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

@Configuration(proxyBeanMethods = false)
class BadgeRequirementTypesConfig {

    @Bean
    RouterFunction<ServerResponse> badgeRequirementTypes() {
        var typeNames = Arrays.stream(RequirementType.values()).map(RequirementType::name).toList();
        return RouterFunctions.route()
                .GET("/badge-requirement-types", request -> ServerResponse.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(typeNames))
                .build();
    }
}
