package ma.locavite.admin.spec;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.User;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class UserSpecifications {

    private UserSpecifications() {
    }

    public static Specification<User> filter(
            String search,
            String role,
            String status,
            String documentStatus,
            boolean includeDeleted) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (!includeDeleted) {
                predicates.add(cb.isFalse(root.get("deleted")));
            }

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("nom")), pattern),
                        cb.like(cb.lower(root.get("prenom")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("telephone")), pattern)
                ));
            }

            if (role != null && !role.isBlank()) {
                String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
                Subquery<Long> roleSubquery = query.subquery(Long.class);
                Root<User> subUser = roleSubquery.from(User.class);
                Join<User, Role> subRoles = subUser.join("roles");
                roleSubquery.select(subUser.get("id"))
                        .where(
                                cb.equal(subUser.get("id"), root.get("id")),
                                cb.equal(cb.upper(subRoles.get("name")), normalizedRole)
                        );
                predicates.add(cb.exists(roleSubquery));
            }

            if (status != null && !status.isBlank()) {
                String normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
                if ("ACTIVE".equals(normalizedStatus)) {
                    predicates.add(cb.isTrue(root.get("active")));
                } else if ("INACTIVE".equals(normalizedStatus)) {
                    predicates.add(cb.isFalse(root.get("active")));
                }
            }

            if (documentStatus != null && !documentStatus.isBlank()) {
                String normalizedDocStatus = documentStatus.trim().toUpperCase(Locale.ROOT);
                if ("NONE".equals(normalizedDocStatus)) {
                    Subquery<Long> anyDoc = query.subquery(Long.class);
                    Root<Document> docRoot = anyDoc.from(Document.class);
                    anyDoc.select(docRoot.get("id")).where(cb.equal(docRoot.get("user").get("id"), root.get("id")));
                    predicates.add(cb.not(cb.exists(anyDoc)));
                } else if ("PENDING".equals(normalizedDocStatus)) {
                    predicates.add(existsDocWithStatus(query, cb, root, DocumentStatus.PENDING));
                } else if ("REJECTED".equals(normalizedDocStatus)) {
                    predicates.add(existsDocWithStatus(query, cb, root, DocumentStatus.REJECTED));
                    predicates.add(cb.not(existsDocWithStatus(query, cb, root, DocumentStatus.PENDING)));
                } else if ("VALIDATED".equals(normalizedDocStatus) || "VERIFIED".equals(normalizedDocStatus)) {
                    predicates.add(existsDocWithStatus(query, cb, root, DocumentStatus.VALIDATED));
                    predicates.add(cb.not(existsDocWithStatus(query, cb, root, DocumentStatus.PENDING)));
                    predicates.add(cb.not(existsDocWithStatus(query, cb, root, DocumentStatus.REJECTED)));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Predicate existsDocWithStatus(
            jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            Root<User> root,
            DocumentStatus status) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<Document> docRoot = sub.from(Document.class);
        sub.select(docRoot.get("id")).where(
                cb.equal(docRoot.get("user").get("id"), root.get("id")),
                cb.equal(docRoot.get("status"), status)
        );
        return cb.exists(sub);
    }
}
