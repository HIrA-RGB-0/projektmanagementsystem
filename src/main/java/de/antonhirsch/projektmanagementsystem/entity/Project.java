package de.antonhirsch.projektmanagementsystem.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Repräsentiert ein Projekt innerhalb eines Mandanten.
 *
 * <p>Projektleitungen und Mitarbeitende werden getrennt gespeichert, damit
 * Verantwortlichkeiten und Berechtigungen eindeutig ausgewertet werden können.
 * Der Projektstatus steuert zusätzlich, ob ein Projekt aktiv, abgeschlossen
 * oder archiviert ist.</p>
 */
@Entity
@Table(
        name = "projects",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_project_name_per_tenant",
                        columnNames = {"tenant_id", "name"}
                )
        }
)
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 2000)
    private String description;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectStatus status = ProjectStatus.ACTIVE;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToMany
    @JoinTable(
            name = "project_leads",
            joinColumns = @JoinColumn(name = "project_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_project_lead",
                    columnNames = {"project_id", "user_id"}
            )
    )
    private Set<User> projectLeads = new HashSet<>();

    @ManyToMany
    @JoinTable(
            name = "project_employees",
            joinColumns = @JoinColumn(name = "project_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_project_employee",
                    columnNames = {"project_id", "user_id"}
            )
    )
    private Set<User> employees = new HashSet<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime updatedAt;

    @Column
    private LocalDateTime completedAt;

    /**
     * Erforderlich für JPA und die formularbasierte Erstellung über Vaadin.
     */
    public Project() {
    }

    public Project(String name, String description, ProjectStatus status, Tenant tenant) {
        setName(name);
        setDescription(description);
        setStatus(status);
        setTenant(tenant);
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();

        ensureDefaults();

        this.createdAt = now;
        this.updatedAt = now;

        synchronizeCompletedAt(now);
    }

    @PreUpdate
    protected void onUpdate() {
        LocalDateTime now = LocalDateTime.now();

        ensureDefaults();

        this.updatedAt = now;

        synchronizeCompletedAt(now);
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = trimToNull(description);
    }

    public ProjectStatus getStatus() {
        return status;
    }

    /**
     * Setzt den Projektstatus und hält den Abschlusszeitpunkt konsistent.
     */
    public void setStatus(ProjectStatus status) {
        this.status = status != null ? status : ProjectStatus.ACTIVE;
        synchronizeCompletedAt(LocalDateTime.now());
    }

    public Tenant getTenant() {
        return tenant;
    }

    public void setTenant(Tenant tenant) {
        this.tenant = tenant;
    }

    public Set<User> getProjectLeads() {
        return projectLeads;
    }

    /**
     * Ersetzt die Projektleitungen.
     *
     * <p>Fachliche Pflichtprüfungen, etwa ob mindestens eine Projektleitung
     * vorhanden ist, erfolgen bewusst in der Service-Schicht.</p>
     */
    public void setProjectLeads(Set<User> projectLeads) {
        this.projectLeads = projectLeads != null
                ? new HashSet<>(projectLeads)
                : new HashSet<>();
    }

    public Set<User> getEmployees() {
        return employees;
    }

    public void setEmployees(Set<User> employees) {
        this.employees = employees != null
                ? new HashSet<>(employees)
                : new HashSet<>();
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    /**
     * Liefert den relevantesten Änderungszeitpunkt für Übersichten.
     */
    public LocalDateTime getLastActivityAt() {
        LocalDateTime lastActivityAt = updatedAt != null ? updatedAt : createdAt;

        if (completedAt != null && (lastActivityAt == null || completedAt.isAfter(lastActivityAt))) {
            return completedAt;
        }

        return lastActivityAt;
    }

    public void complete() {
        setStatus(ProjectStatus.COMPLETED);
    }

    public void archive() {
        setStatus(ProjectStatus.ARCHIVED);
    }

    public void activate() {
        setStatus(ProjectStatus.ACTIVE);
    }

    public boolean isProjectLead(User user) {
        return containsUser(this.projectLeads, user);
    }

    public boolean isEmployee(User user) {
        return containsUser(this.employees, user);
    }

    private void ensureDefaults() {
        if (this.status == null) {
            this.status = ProjectStatus.ACTIVE;
        }

        if (this.projectLeads == null) {
            this.projectLeads = new HashSet<>();
        }

        if (this.employees == null) {
            this.employees = new HashSet<>();
        }
    }

    private void synchronizeCompletedAt(LocalDateTime timestamp) {
        if (this.status == ProjectStatus.COMPLETED) {
            if (this.completedAt == null) {
                this.completedAt = timestamp;
            }

            return;
        }

        if (this.status == ProjectStatus.ACTIVE) {
            this.completedAt = null;
        }
    }

    private boolean containsUser(Set<User> users, User user) {
        if (user == null || users == null) {
            return false;
        }

        return users.stream()
                .anyMatch(existingUser -> isSameUser(existingUser, user));
    }

    private boolean isSameUser(User firstUser, User secondUser) {
        if (firstUser == null || secondUser == null) {
            return false;
        }

        if (firstUser.getId() != null && secondUser.getId() != null) {
            return firstUser.getId().equals(secondUser.getId());
        }

        return firstUser == secondUser;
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

        if (!(object instanceof Project project)) {
            return false;
        }

        return this.id != null && this.id.equals(project.id);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}