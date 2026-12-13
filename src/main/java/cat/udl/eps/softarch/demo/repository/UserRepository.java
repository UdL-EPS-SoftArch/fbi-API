package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@RepositoryRestResource
public interface UserRepository extends CrudRepository<User, Long>, PagingAndSortingRepository<User, Long> {

  // Administrators can still look up suspended accounts for moderation.
  String DISCOVERABLE_CLAUSE =
      "(u.role <> 'ADMIN' AND u.suspended = false AND u.deletedAt IS NULL) " +
      "OR u.username = ?#{authentication.name} " +
      "OR ?#{hasRole('ADMIN')} = true";

  @Override
  @Query("SELECT u FROM User u WHERE " + DISCOVERABLE_CLAUSE)
  Page<User> findAll(Pageable pageable);

  @Override
  @Query("SELECT u FROM User u WHERE u.id = :id AND (" + DISCOVERABLE_CLAUSE + ")")
  Optional<User> findById(@Param("id") Long id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.username = :username")
  @RestResource(exported = false)
  Optional<User> findByUsernameForUpdate(@Param("username") String username);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.id = :id")
  @RestResource(exported = false)
  Optional<User> findByIdForUpdate(@Param("id") Long id);

  // Locked together so that two administrators cannot both delete themselves as the last one (US-EST-48)
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.role = 'ADMIN' AND u.deletedAt IS NULL")
  @RestResource(exported = false)
  List<User> findActiveAdministratorsForUpdate();

  // Accounts are deleted with password confirmation through /account-deletions (US-EST-48),
  // which anonymizes them instead of removing the rows that results and reports point to
  @Override
  @RestResource(exported = false)
  void deleteById(Long id);

  @Override
  @RestResource(exported = false)
  void delete(User entity);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.id = :id AND u.role = 'STUDENT'")
  @RestResource(exported = false)
  Optional<User> findStudentForBadgeEvaluation(@Param("id") Long id);

  // Used for authentication (BasicUserDetailsService): must not be filtered
  @RestResource(exported = false)
  Optional<User> findByUsername(@Param("username") String username);

  @RestResource(path = "findByUsername", rel = "findByUsername")
  @Query("SELECT u FROM User u WHERE u.username = :username AND (" + DISCOVERABLE_CLAUSE + ")")
  Optional<User> findDiscoverableByUsername(@Param("username") String username);

  @RestResource(path = "publicProfile", rel = "publicProfile")
  @Query("""
      SELECT new cat.udl.eps.softarch.demo.repository.PublicProfile(
          u.id, u.username, COALESCE(u.profilePublic, true),
          CASE WHEN COALESCE(u.profilePublic, true) = true THEN u.profilePicture ELSE null END,
          CASE WHEN COALESCE(u.profilePublic, true) = true AND u.showFullName = true THEN u.fullName ELSE null END,
          CASE WHEN COALESCE(u.profilePublic, true) = true AND u.showEmail = true THEN u.email ELSE null END)
      FROM User u
      WHERE u.username = :username AND u.role = 'STUDENT' AND u.suspended = false AND u.deletedAt IS NULL
      """)
  Optional<PublicProfile> findPublicProfile(@Param("username") String username);

  @RestResource(exported = false)
  Optional<User> findByEmail(String email);

  // Login accepts the email or the username (US-AUT-02); not filtered, internal use only
  @RestResource(exported = false)
  default Optional<User> findByLoginIdentifier(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      return Optional.empty();
    }
    String trimmed = identifier.trim();
    return findByEmail(trimmed).or(() -> findByUsername(trimmed));
  }

  // Internal use (registration duplicate check): not exported, so the API does not reveal which
  // usernames are registered (Sprint 1 review, recommendation 2)
  @RestResource(exported = false)
  boolean existsByUsername(@Param("username") String username);

  // Internal use (registration duplicate check): not exported so that the API
  // does not reveal which emails are registered
  @RestResource(exported = false)
  boolean existsByEmail(String email);

  // Unverified accounts to delete automatically (US-AUT-07); internal use only
  @RestResource(exported = false)
  List<User> findByEmailVerifiedFalseAndCreatedAtBefore(Instant cutoff);

  @Query("SELECT u FROM User u WHERE u.username LIKE CONCAT('%', :text, '%') AND (" + DISCOVERABLE_CLAUSE + ")")
  List<User> findByUsernameContaining(@Param("text") String text);
}
