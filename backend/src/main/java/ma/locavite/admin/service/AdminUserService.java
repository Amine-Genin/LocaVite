package ma.locavite.admin.service;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import ma.locavite.admin.domain.UserActionLog;
import ma.locavite.admin.dto.AdminUserResponse;
import ma.locavite.admin.dto.AdminUserUpdateRequest;
import ma.locavite.admin.dto.UserActionLogResponse;
import ma.locavite.admin.repository.UserActionLogRepository;
import ma.locavite.auth.domain.RoleType;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.exception.EmailAlreadyExistsException;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.common.exception.UserNotFoundException;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.dto.DocumentResponse;
import ma.locavite.document.dto.VerifyDocumentRequest;
import ma.locavite.document.exception.DocumentNotFoundException;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.DocumentService;
import ma.locavite.payment.repository.PaymentRepository;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminUserService {

    private final UserRepository userRepository;
    private final UserService userService;
    private final ReservationRepository reservationRepository;
    private final PaymentRepository paymentRepository;
    private final DocumentRepository documentRepository;
    private final DocumentService documentService;
    private final UserActionLogRepository actionLogRepository;

    public AdminUserService(
            UserRepository userRepository,
            UserService userService,
            ReservationRepository reservationRepository,
            PaymentRepository paymentRepository,
            DocumentRepository documentRepository,
            DocumentService documentService,
            UserActionLogRepository actionLogRepository
    ) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.reservationRepository = reservationRepository;
        this.paymentRepository = paymentRepository;
        this.documentRepository = documentRepository;
        this.documentService = documentService;
        this.actionLogRepository = actionLogRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> getUsers(
            String role,
            Boolean active,
            LocalDate dateFrom,
            LocalDate dateTo,
            Boolean documentsVerified,
            String search,
            Pageable pageable
    ) {
        return userRepository.findAll(buildSpecification(role, active, dateFrom, dateTo, documentsVerified, search), pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUser(Long userId) {
        return toResponse(findUser(userId));
    }

    @Transactional
    public AdminUserResponse updateUser(Long userId, AdminUserUpdateRequest request) {
        User user = findUser(userId);
        String email = request.getEmail().trim();
        if (!user.getEmail().equalsIgnoreCase(email) && userRepository.existsByEmailIgnoreCaseAndIdNot(email, userId)) {
            throw new EmailAlreadyExistsException("L'adresse email est déjà utilisée : " + email);
        }

        user.setNom(request.getNom().trim());
        user.setPrenom(request.getPrenom().trim());
        user.setEmail(email);
        user.setTelephone(request.getTelephone().trim());
        User saved = userRepository.save(user);
        logAction(saved, "USER_UPDATED", "fields=nom,prenom,email,telephone");
        return toResponse(saved);
    }

    @Transactional
    public AdminUserResponse changeRoles(Long userId, Set<String> roles) {
        User target = findUser(userId);
        boolean wasActiveAdministrator = isActiveAdministrator(target);
        boolean retainsAdmin = roles != null && roles.stream()
                .anyMatch(role -> RoleType.ADMIN.name().equalsIgnoreCase(role));
        userService.assignRole(userId, roles);
        if (wasActiveAdministrator && !retainsAdmin) {
            ensureAtLeastOneActiveAdministratorRemains();
        }

        User saved = findUser(userId);
        logAction(saved, "USER_ROLES_UPDATED", "roles=" + saved.getRoles().stream()
                .map(role -> role.getName())
                .sorted()
                .collect(Collectors.joining(",")));
        return toResponse(saved);
    }

    @Transactional
    public AdminUserResponse setActive(Long userId, boolean active) {
        User user = findUser(userId);
        if (!active) {
            ensureNotCurrentAdministrator(user);
            if (isActiveAdministrator(user)) {
                ensureAnotherActiveAdministratorExists();
            }
            user.setActif(false);
            logAction(user, "USER_DEACTIVATED", "active=false");
        } else {
            user.setActif(true);
            user.setDeletedAt(null);
            logAction(user, "USER_ACTIVATED", "active=true");
        }
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public void softDelete(Long userId) {
        User user = findUser(userId);
        ensureNotCurrentAdministrator(user);
        if (isActiveAdministrator(user)) {
            ensureAnotherActiveAdministratorExists();
        }
        user.setActif(false);
        user.setDeletedAt(LocalDateTime.now());
        userRepository.save(user);
        logAction(user, "USER_DELETED", "deletedAt=" + user.getDeletedAt());
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> getDocuments(Long userId) {
        findUser(userId);
        User admin = getCurrentAdministrator();
        return documentRepository.findByUserIdOrderByUploadedAtDesc(userId).stream()
                .map(document -> documentService.getDocumentById(admin, document.getId()))
                .toList();
    }

    @Transactional
    public DocumentResponse verifyDocument(Long userId, Long documentId, VerifyDocumentRequest request) {
        findUser(userId);
        Document document = documentRepository.findByIdAndUserId(documentId, userId)
                .orElseThrow(() -> new DocumentNotFoundException("Document non trouvé pour cet utilisateur"));
        User admin = getCurrentAdministrator();
        DocumentResponse response = documentService.verifyDocument(document.getId(), request, admin);
        logAction(document.getUser(), "USER_DOCUMENT_VERIFIED",
                "documentId=" + documentId + ",status=" + request.getStatus());
        return response;
    }

    @Transactional(readOnly = true)
    public List<UserActionLogResponse> getActionHistory(Long userId) {
        findUser(userId);
        return actionLogRepository.findByUserIdOrderByTimestampDesc(userId).stream()
                .map(log -> new UserActionLogResponse(
                        log.getId(),
                        log.getUser().getId(),
                        log.getAction(),
                        log.getAdmin() != null ? log.getAdmin().getId() : null,
                        log.getDetails(),
                        log.getTimestamp()
                ))
                .toList();
    }

    private Specification<User> buildSpecification(
            String role,
            Boolean active,
            LocalDate dateFrom,
            LocalDate dateTo,
            Boolean documentsVerified,
            String search
    ) {
        return (root, query, cb) -> {
            Predicate predicate = cb.conjunction();
            if (role != null && !role.isBlank()) {
                predicate = cb.and(predicate, cb.equal(
                        cb.upper(root.join("roles", JoinType.INNER).get("name")),
                        role.trim().toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", "")
                ));
                query.distinct(true);
            }
            if (active != null) {
                predicate = cb.and(predicate, cb.equal(root.get("actif"), active));
            }
            if (dateFrom != null) {
                predicate = cb.and(predicate, cb.greaterThanOrEqualTo(
                        root.get("createdAt"), dateFrom.atStartOfDay()));
            }
            if (dateTo != null) {
                predicate = cb.and(predicate, cb.lessThan(
                        root.get("createdAt"), dateTo.plusDays(1).atStartOfDay()));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicate = cb.and(predicate, cb.or(
                        cb.like(cb.lower(root.get("nom")), pattern),
                        cb.like(cb.lower(root.get("prenom")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("telephone")), pattern),
                        cb.like(
                                cb.concat(cb.concat(cb.lower(root.get("nom")), " "), cb.lower(root.get("prenom"))),
                                pattern
                        ),
                        cb.like(
                                cb.concat(cb.concat(cb.lower(root.get("prenom")), " "), cb.lower(root.get("nom"))),
                                pattern
                        )
                ));
            }
            if (documentsVerified != null) {
                Subquery<Long> anyDocument = query.subquery(Long.class);
                var documentRoot = anyDocument.from(Document.class);
                anyDocument.select(cb.literal(1L))
                        .where(cb.equal(documentRoot.get("user").get("id"), root.get("id")));

                Subquery<Long> unverifiedDocument = query.subquery(Long.class);
                var unverifiedRoot = unverifiedDocument.from(Document.class);
                unverifiedDocument.select(cb.literal(1L))
                        .where(
                                cb.equal(unverifiedRoot.get("user").get("id"), root.get("id")),
                                cb.notEqual(unverifiedRoot.get("status"), DocumentStatus.VALIDATED)
                        );

                Predicate allDocumentsVerified = cb.and(
                        cb.exists(anyDocument),
                        cb.not(cb.exists(unverifiedDocument))
                );
                predicate = cb.and(predicate,
                        documentsVerified ? allDocumentsVerified : cb.not(allDocumentsVerified));
            }
            return predicate;
        };
    }

    private AdminUserResponse toResponse(User user) {
        List<Document> documents = documentRepository.findByUserIdOrderByUploadedAtDesc(user.getId());
        boolean documentsVerified = !documents.isEmpty()
                && documents.stream().allMatch(document -> document.getStatus() == DocumentStatus.VALIDATED);
        BigDecimal totalSpent = paymentRepository.sumSuccessAmountByUserId(user.getId());
        return new AdminUserResponse(
                user.getId(),
                user.getNom(),
                user.getPrenom(),
                user.getEmail(),
                user.getTelephone(),
                user.getPreferenceNotification().name(),
                user.getNotificationOptIn(),
                user.getRoles().stream().map(role -> role.getName()).collect(Collectors.toSet()),
                user.getCreatedAt(),
                user.isActif(),
                user.getDeletedAt(),
                user.getLastLoginAt(),
                reservationRepository.countByUserId(user.getId()),
                totalSpent != null ? totalSpent : BigDecimal.ZERO,
                documentsVerified
        );
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'id : " + userId));
    }

    private void logAction(User target, String action, String details) {
        actionLogRepository.save(new UserActionLog(target, action, getCurrentAdministrator(), details));
    }

    private User getCurrentAdministrator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getName() == null || "anonymousUser".equals(authentication.getName())) {
            throw new AccessDeniedException("Authentification administrateur requise");
        }
        User administrator = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Administrateur introuvable"));
        boolean isAdmin = administrator.getRoles().stream()
                .anyMatch(role -> RoleType.ADMIN.name().equalsIgnoreCase(role.getName()));
        if (!administrator.isEnabled() || !isAdmin) {
            throw new AccessDeniedException("Accès réservé aux administrateurs actifs");
        }
        return administrator;
    }

    private boolean isActiveAdministrator(User user) {
        return user.isEnabled() && user.getRoles().stream()
                .anyMatch(role -> RoleType.ADMIN.name().equalsIgnoreCase(role.getName()));
    }

    private void ensureAnotherActiveAdministratorExists() {
        if (userRepository.countActiveAdministrators() <= 1) {
            throw new IllegalStateException("Impossible de désactiver ou retirer le rôle du dernier administrateur actif");
        }
    }

    private void ensureAtLeastOneActiveAdministratorRemains() {
        if (userRepository.countActiveAdministrators() == 0) {
            throw new IllegalStateException("Impossible de retirer le rôle du dernier administrateur actif");
        }
    }

    private void ensureNotCurrentAdministrator(User user) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && user.getEmail().equalsIgnoreCase(authentication.getName())) {
            throw new IllegalStateException("Un administrateur ne peut pas désactiver ou supprimer son propre compte");
        }
    }
}
