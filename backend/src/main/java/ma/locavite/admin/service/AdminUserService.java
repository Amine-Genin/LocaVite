package ma.locavite.admin.service;

import ma.locavite.admin.dto.AdminUserResponse;
import ma.locavite.admin.dto.AdminUserExportRow;
import ma.locavite.admin.dto.AdminUserStatsResponse;
import ma.locavite.admin.dto.AuditLogResponse;
import ma.locavite.admin.spec.UserSpecifications;
import ma.locavite.audit.domain.AuditLog;
import ma.locavite.audit.repository.AuditLogRepository;
import ma.locavite.audit.service.AuditLogService;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.dto.UserResponse;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.common.exception.UserNotFoundException;
import ma.locavite.document.domain.Document;
import ma.locavite.document.domain.DocumentStatus;
import ma.locavite.document.dto.DocumentResponse;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.document.service.MinioService;
import ma.locavite.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository userRepository;
    private final DocumentRepository documentRepository;
    private final MinioService minioService;
    private final AuditLogRepository auditLogRepository;
    private final AuditLogService auditLogService;
    private final UserService userService;

    public AdminUserService(
            UserRepository userRepository,
            DocumentRepository documentRepository,
            MinioService minioService,
            AuditLogRepository auditLogRepository,
            AuditLogService auditLogService,
            UserService userService) {
        this.userRepository = userRepository;
        this.documentRepository = documentRepository;
        this.minioService = minioService;
        this.auditLogRepository = auditLogRepository;
        this.auditLogService = auditLogService;
        this.userService = userService;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> searchUsers(
            String search,
            String role,
            String status,
            String documentStatus,
            boolean includeDeleted,
            Pageable pageable) {
        Page<User> usersPage = userRepository.findAll(
                UserSpecifications.filter(search, role, status, documentStatus, includeDeleted),
                pageable);

        List<Long> userIds = usersPage.getContent().stream().map(User::getId).toList();
        Map<Long, List<Document>> docsByUserId = userIds.isEmpty()
                ? Map.of()
                : documentRepository.findByUserIdInOrderByUploadedAtDesc(userIds).stream()
                        .collect(Collectors.groupingBy(doc -> doc.getUser().getId()));

        return usersPage.map(user -> toAdminUserResponse(user, docsByUserId.getOrDefault(user.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public Page<AdminUserExportRow> searchUsersForExport(
            String search,
            String status,
            String documentStatus,
            boolean includeDeleted,
            Pageable pageable) {
        Page<User> usersPage = userRepository.findAll(
                UserSpecifications.filter(search, "CLIENT", status, documentStatus, includeDeleted),
                pageable);
        List<Long> userIds = usersPage.getContent().stream().map(User::getId).toList();
        Map<Long, List<Document>> docsByUserId = userIds.isEmpty()
                ? Map.of()
                : documentRepository.findByUserIdInOrderByUploadedAtDesc(userIds).stream()
                        .collect(Collectors.groupingBy(doc -> doc.getUser().getId()));

        return usersPage.map(user -> new AdminUserExportRow(
                user.getId(),
                user.getNom(),
                user.getPrenom(),
                user.getEmail(),
                user.getTelephone(),
                user.getRoles().stream().map(Role::getName).collect(Collectors.toCollection(LinkedHashSet::new)),
                user.getActive(),
                user.getDeleted(),
                user.getCreatedAt(),
                computeDocumentStatusSummary(docsByUserId.getOrDefault(user.getId(), List.of()))
        ));
    }

    @Transactional(readOnly = true)
    public AdminUserStatsResponse getStats() {
        return new AdminUserStatsResponse(
                userRepository.countByDeletedFalse(),
                userRepository.countByDeletedFalseAndActiveTrue(),
                userRepository.countByDeletedFalseAndActiveFalse(),
                userRepository.countActiveByRole("CLIENT"),
                userRepository.countActiveByRole("AGENCE"),
                userRepository.countActiveByRole("ADMIN"),
                documentRepository.countDistinctUsersByStatus(DocumentStatus.PENDING)
        );
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id));
        List<Document> docs = documentRepository.findByUserIdOrderByUploadedAtDesc(id);
        return toAdminUserResponse(user, docs);
    }

    @Transactional
    public UserResponse assignRoles(Long id, Set<String> roles) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id));
        Set<String> previousRoles = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream().map(Role::getName).collect(Collectors.toCollection(LinkedHashSet::new));
        UserResponse updated = userService.assignRole(id, roles);
        recordAudit(
                "USER_ROLES_UPDATED",
                "USER",
                String.valueOf(id),
                Map.of("roles", previousRoles),
                Map.of("roles", roles),
                Map.of("targetUserId", id)
        );
        return updated;
    }

    @Transactional
    public AdminUserResponse updateUserStatus(Long id, boolean active) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id));

        if (!active && isCurrentAuthenticatedUser(user)) {
            throw new IllegalArgumentException("Un administrateur ne peut pas désactiver son propre compte");
        }

        Map<String, Object> oldValue = Map.of("active", Boolean.TRUE.equals(user.getActive()));
        user.setActive(active);
        User saved = userRepository.save(user);
        recordAudit(
                active ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                "USER",
                String.valueOf(id),
                oldValue,
                Map.of("active", active),
                Map.of("targetUserId", id)
        );

        List<Document> docs = documentRepository.findByUserIdOrderByUploadedAtDesc(id);
        return toAdminUserResponse(saved, docs);
    }

    @Transactional
    public void softDeleteUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id));

        if (isCurrentAuthenticatedUser(user)) {
            throw new IllegalArgumentException("Un administrateur ne peut pas supprimer son propre compte");
        }

        Map<String, Object> oldValue = Map.of(
                "active", Boolean.TRUE.equals(user.getActive()),
                "deleted", Boolean.TRUE.equals(user.getDeleted())
        );
        user.setDeleted(true);
        user.setActive(false);
        user.setDeletedAt(LocalDateTime.now());
        userRepository.save(user);

        recordAudit(
                "USER_SOFT_DELETED",
                "USER",
                String.valueOf(id),
                oldValue,
                Map.of("active", false, "deleted", true),
                Map.of("targetUserId", id)
        );
    }

    @Transactional(readOnly = true)
    public List<DocumentResponse> getUserDocuments(Long id) {
        if (!userRepository.existsById(id)) {
            throw new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id);
        }
        return documentRepository.findByUserIdOrderByUploadedAtDesc(id).stream()
                .map(doc -> DocumentResponse.fromEntity(doc, safePresignedUrl(doc.getPath())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getUserAuditHistory(Long id) {
        if (!userRepository.existsById(id)) {
            throw new UserNotFoundException("Utilisateur non trouvé avec l'id : " + id);
        }

        List<AuditLog> directLogs = auditLogRepository.findUserRelatedLogs(id, String.valueOf(id));
        List<String> docIds = documentRepository.findByUserIdOrderByUploadedAtDesc(id).stream()
                .map(doc -> String.valueOf(doc.getId()))
                .toList();

        Map<Long, AuditLog> merged = new LinkedHashMap<>();
        directLogs.forEach(entry -> merged.put(entry.getId(), entry));
        if (!docIds.isEmpty()) {
            auditLogRepository.findByEntityAndEntityIdInOrderByTimestampDesc("DOCUMENT", docIds)
                    .forEach(entry -> merged.put(entry.getId(), entry));
        }

        return merged.values().stream()
                .sorted(Comparator.comparing(AuditLog::getTimestamp).reversed())
                .map(entry -> new AuditLogResponse(
                        entry.getId(),
                        entry.getUserId(),
                        entry.getAction(),
                        entry.getEntity(),
                        entry.getEntityId(),
                        entry.getIp(),
                        entry.getUserAgent(),
                        entry.getTimestamp(),
                        entry.getDetails()
                ))
                .toList();
    }

    private AdminUserResponse toAdminUserResponse(User user, List<Document> docs) {
        Set<String> roleNames = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream().map(Role::getName).collect(Collectors.toCollection(LinkedHashSet::new));

        List<DocumentResponse> docResponses = docs.stream()
                .map(doc -> DocumentResponse.fromEntity(doc, safePresignedUrl(doc.getPath())))
                .toList();

        return new AdminUserResponse(
                user.getId(),
                user.getNom(),
                user.getPrenom(),
                user.getEmail(),
                user.getTelephone(),
                roleNames,
                user.getActive(),
                user.getDeleted(),
                user.getCreatedAt(),
                user.getDeletedAt(),
                docResponses,
                computeDocumentStatusSummary(docs)
        );
    }

    private String computeDocumentStatusSummary(List<Document> docs) {
        if (docs == null || docs.isEmpty()) {
            return "NONE";
        }
        boolean hasPending = docs.stream().anyMatch(d -> d.getStatus() == DocumentStatus.PENDING);
        if (hasPending) {
            return "PENDING";
        }
        boolean hasRejected = docs.stream().anyMatch(d -> d.getStatus() == DocumentStatus.REJECTED);
        if (hasRejected) {
            return "REJECTED";
        }
        return "VALIDATED";
    }

    private String safePresignedUrl(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        try {
            return minioService.getPresignedUrl(path);
        } catch (Exception ex) {
            log.debug("Impossible de générer l'URL pré-signée pour [{}] : {}", path, ex.getMessage());
            return null;
        }
    }

    private boolean isCurrentAuthenticatedUser(User target) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getName() != null && target.getEmail().equalsIgnoreCase(auth.getName());
    }

    private void recordAudit(String action, String entity, String entityId,
                             Object oldValue, Object newValue, Object details) {
        auditLogService.recordFromCurrentRequest(
                resolveCurrentActorId(), action, entity, entityId, oldValue, newValue, details);
    }

    private Long resolveCurrentActorId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return null;
        }
        if (auth.getPrincipal() instanceof User user) {
            return user.getId();
        }
        if (auth.getName() != null) {
            return userRepository.findByEmail(auth.getName()).map(User::getId).orElse(null);
        }
        return null;
    }
}
