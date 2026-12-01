package ma.locavite.auth.repository;

import ma.locavite.auth.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByDeletedFalse();

    long countByDeletedFalseAndActiveTrue();

    long countByDeletedFalseAndActiveFalse();

    @Query("SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r WHERE u.deleted = false AND UPPER(r.name) = UPPER(:roleName)")
    long countActiveByRole(@Param("roleName") String roleName);
}

