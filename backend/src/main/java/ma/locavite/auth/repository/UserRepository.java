package ma.locavite.auth.repository;

import ma.locavite.auth.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    boolean existsByEmail(String email);
    Optional<User> findByEmail(String email);

    @Query("SELECT COUNT(u) FROM User u JOIN u.roles role WHERE u.actif = true AND u.deletedAt IS NULL AND role.name = 'ADMIN'")
    long countActiveAdministrators();

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
}

