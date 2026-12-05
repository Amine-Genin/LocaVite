package ma.locavite.ocr.domain;

import jakarta.persistence.*;
import ma.locavite.document.domain.DocumentType;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "ocr_results")
public class OcrResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id")
    private Long documentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 30)
    private DocumentType documentType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "champs", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> champs = new HashMap<>();

    @Column(name = "confiance", nullable = false)
    private Double confiance;

    @Column(name = "texte_brut", columnDefinition = "TEXT")
    private String texteBrut;

    @Column(name = "verification_manuelle", nullable = false)
    private boolean verificationManuelle;

    @Column(name = "validation_croisee_valide", nullable = false)
    private boolean validationCroiseeValide = true;

    @Column(name = "alertes_fraude", columnDefinition = "TEXT")
    private String alertesFraude;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public OcrResult() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
    }

    public DocumentType getDocumentType() {
        return documentType;
    }

    public void setDocumentType(DocumentType documentType) {
        this.documentType = documentType;
    }

    public Map<String, Object> getChamps() {
        return champs;
    }

    public void setChamps(Map<String, Object> champs) {
        this.champs = champs != null ? champs : new HashMap<>();
    }

    public Double getConfiance() {
        return confiance;
    }

    public void setConfiance(Double confiance) {
        this.confiance = confiance;
    }

    public String getTexteBrut() {
        return texteBrut;
    }

    public void setTexteBrut(String texteBrut) {
        this.texteBrut = texteBrut;
    }

    public boolean isVerificationManuelle() {
        return verificationManuelle;
    }

    public void setVerificationManuelle(boolean verificationManuelle) {
        this.verificationManuelle = verificationManuelle;
    }

    public boolean isValidationCroiseeValide() {
        return validationCroiseeValide;
    }

    public void setValidationCroiseeValide(boolean validationCroiseeValide) {
        this.validationCroiseeValide = validationCroiseeValide;
    }

    public String getAlertesFraude() {
        return alertesFraude;
    }

    public void setAlertesFraude(String alertesFraude) {
        this.alertesFraude = alertesFraude;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
