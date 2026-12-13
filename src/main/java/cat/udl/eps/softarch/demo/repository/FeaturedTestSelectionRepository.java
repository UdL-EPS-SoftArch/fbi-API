package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.FeaturedTestSelection;
import org.springframework.data.repository.Repository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

@RepositoryRestResource(path = "featured-test-selections")
public interface FeaturedTestSelectionRepository extends Repository<FeaturedTestSelection, Long> {
    <S extends FeaturedTestSelection> S save(S selection);
}
