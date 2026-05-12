package de.antonhirsch.projektmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Repräsentiert einen Mandanten zur fachlichen Trennung projektbezogener Daten.
 *
 * <p>Mandanten dienen als organisatorische Klammer für Projekte und ermöglichen,
 * projektbezogene Daten eindeutig einem Kunden- oder Organisationskontext
 * zuzuordnen.</p>
 */
@Entity
@Table(
        name = "tenants",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_tenant_name",
                        columnNames = "name"
                )
        }
)
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 150)
    private String name;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TenantStatus status = TenantStatus.AVAILABLE;

    @Column(length = 2000)
    private String notes;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime updatedAt;

    /**
     * Erforderlich für JPA und die formularbasierte Erstellung über Vaadin.
     */
    public Tenant() {
    }

    public Tenant(String name) {
        setName(name);
        setStatus(TenantStatus.AVAILABLE);
    }

    public Tenant(String name, TenantStatus status, String notes) {
        setName(name);
        setStatus(status);
        setNotes(notes);
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();

        ensureDefaults();

        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        ensureDefaults();

        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = trimToNull(name);
    }

    public TenantStatus getStatus() {
        return status;
    }

    public void setStatus(TenantStatus status) {
        this.status = status != null ? status : TenantStatus.AVAILABLE;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = trimToNull(notes);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Liefert den relevantesten Änderungszeitpunkt für Übersichten.
     */
    public LocalDateTime getLastActivityAt() {
        return updatedAt != null ? updatedAt : createdAt;
    }

    private void ensureDefaults() {
        if (this.status == null) {
            this.status = TenantStatus.AVAILABLE;
        }
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof Tenant tenant)) {
            return false;
        }

        return this.id != null && this.id.equals(tenant.id);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}