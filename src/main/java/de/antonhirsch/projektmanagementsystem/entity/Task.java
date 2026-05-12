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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Repräsentiert eine Aufgabe innerhalb eines Projekts.
 *
 * <p>Eine Aufgabe ist fachlich immer genau einem Projekt zugeordnet.
 * Benutzerbezogene Zuständigkeiten werden nicht direkt an der Aufgabe gespeichert,
 * sondern ergeben sich über die Beteiligung am jeweiligen Projekt.</p>
 */
@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 2000)
    private String description;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskStatus status = TaskStatus.OPEN;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime updatedAt;

    @Column
    private LocalDateTime completedAt;

    /**
     * Erforderlich für JPA und die formularbasierte Erstellung über Vaadin.
     */
    public Task() {
    }

    public Task(String title, String description, TaskStatus status, Project project) {
        setTitle(title);
        setDescription(description);
        setStatus(status);
        setProject(project);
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

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = trimToNull(title);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = trimToNull(description);
    }

    public TaskStatus getStatus() {
        return status;
    }

    /**
     * Setzt den Aufgabenstatus und hält den Abschlusszeitpunkt konsistent.
     */
    public void setStatus(TaskStatus status) {
        this.status = status != null ? status : TaskStatus.OPEN;
        synchronizeCompletedAt(LocalDateTime.now());
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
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

    private void ensureDefaults() {
        if (this.status == null) {
            this.status = TaskStatus.OPEN;
        }
    }

    private void synchronizeCompletedAt(LocalDateTime timestamp) {
        if (this.status == TaskStatus.DONE) {
            if (this.completedAt == null) {
                this.completedAt = timestamp;
            }

            return;
        }

        this.completedAt = null;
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

        if (!(object instanceof Task task)) {
            return false;
        }

        return this.id != null && this.id.equals(task.id);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}