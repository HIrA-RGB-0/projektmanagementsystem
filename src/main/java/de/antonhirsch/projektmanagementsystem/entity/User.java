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
 * Repräsentiert einen Systembenutzer mit Anmeldedaten, Rolle und Status.
 *
 * <p>Benutzer sind keinem Mandanten direkt zugeordnet. Die fachliche Zuordnung
 * erfolgt über Projekte und deren Mandanten. Der organisatorische Status und
 * die technische Login-Freigabe werden bewusst getrennt gespeichert.</p>
 */
@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_user_username",
                        columnNames = "username"
                )
        }
)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 150)
    private String username;

    @NotBlank
    @Column(nullable = false, length = 255)
    private String password;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status = UserStatus.AVAILABLE;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(length = 2000)
    private String notes;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime updatedAt;

    /**
     * Erforderlich für JPA und die formularbasierte Erstellung über Vaadin.
     */
    public User() {
    }

    public User(String username, String password, Role role) {
        setUsername(username);
        setPassword(password);
        setRole(role);
        setStatus(UserStatus.AVAILABLE);
        setEnabled(true);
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

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = trimToNull(username);
    }

    public String getPassword() {
        return password;
    }

    /**
     * Setzt den gespeicherten Passwort-Hash.
     */
    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public UserStatus getStatus() {
        return status;
    }

    /**
     * Setzt den organisatorischen Status und wendet abhängige Login-Regeln an.
     */
    public void setStatus(UserStatus status) {
        this.status = status != null ? status : UserStatus.AVAILABLE;
        applyLoginRules();
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Setzt die technische Login-Freigabe.
     *
     * <p>Ausgeschiedene Benutzer bleiben unabhängig von der übergebenen
     * Einstellung gesperrt.</p>
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        applyLoginRules();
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

    /**
     * Prüft, ob ein Benutzer sich technisch am System anmelden darf.
     */
    public boolean isLoginAllowed() {
        return enabled && status != UserStatus.TERMINATED;
    }

    private void ensureDefaults() {
        if (this.status == null) {
            this.status = UserStatus.AVAILABLE;
        }

        applyLoginRules();
    }

    private void applyLoginRules() {
        if (this.status == UserStatus.TERMINATED) {
            this.enabled = false;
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

        if (!(object instanceof User user)) {
            return false;
        }

        return this.id != null && this.id.equals(user.id);
    }

    @Override
    public int hashCode() {
        return 31;
    }
}