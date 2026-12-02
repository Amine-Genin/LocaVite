package ma.locavite.auth.repository;

import ma.locavite.auth.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);

    @Query("SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r WHERE UPPER(r.name) IN ('CLIENT', 'ROLE_CLIENT')")
    long countClients();

    @Query("SELECT COUNT(DISTINCT u.id) FROM User u JOIN u.roles r " +
           "WHERE UPPER(r.name) IN ('CLIENT', 'ROLE_CLIENT') AND u.createdAt >= :since")
    long countNewClientsSince(@Param("since") LocalDateTime since);
}

