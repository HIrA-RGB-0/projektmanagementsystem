package de.antonhirsch.projektmanagementsystem.service;

import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.entity.UserStatus;
import de.antonhirsch.projektmanagementsystem.repository.ProjectRepository;
import de.antonhirsch.projektmanagementsystem.repository.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Bündelt die fachliche Benutzerverwaltung inklusive Passwort-Hashing,
 * Rollenverwaltung und Schutzregeln für Benutzerkonten.
 *
 * <p>Der Service stellt sicher, dass Benutzer eindeutig angelegt werden,
 * Passwörter nicht im Klartext gespeichert werden und kritische Schutzregeln
 * wie der Erhalt mindestens eines Admin-Kontos eingehalten werden.</p>
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Sort DEFAULT_USER_SORT =
            Sort.by(Sort.Direction.ASC, "username");

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            ProjectRepository projectRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<User> findAll() {
        return userRepository.findAll(DEFAULT_USER_SORT);
    }

    public List<User> findFilteredUsers(String searchTerm, Role role, UserStatus status) {
        String normalizedSearchTerm = normalizeOptionalSearchTerm(searchTerm);
        Long searchId = parseSearchId(normalizedSearchTerm);

        return userRepository.findFilteredUsers(
                normalizedSearchTerm,
                searchId,
                role,
                status,
                DEFAULT_USER_SORT
        );
    }

    public Optional<User> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }

        return userRepository.findById(id);
    }

    public Optional<User> findByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }

        return userRepository.findByUsername(username.trim());
    }

    public List<User> findByRole(Role role) {
        if (role == null) {
            return List.of();
        }

        return userRepository.findByRole(role, DEFAULT_USER_SORT);
    }

    /**
     * Liefert Benutzer, die in einem Projekt als Projektleitung eingetragen werden dürfen.
     *
     * <p>Admins dürfen ebenfalls als Projektleitung eines Projekts eingeteilt werden.
     * Mitarbeitende werden hier bewusst nicht angeboten, da dies eine Einteilung
     * nach oben wäre.</p>
     */
    public List<User> findProjectLeadCandidates() {
        return findAll()
                .stream()
                .filter(this::isAssignableUser)
                .filter(user -> user.getRole() == Role.ADMIN || user.getRole() == Role.PROJECT_LEAD)
                .toList();
    }

    /**
     * Liefert Benutzer, die in einem Projekt als Mitarbeitende eingetragen werden dürfen.
     *
     * <p>Eine Einteilung nach unten ist erlaubt. Deshalb können Admins,
     * Projektleitungen und Mitarbeitende als Mitarbeitende eines Projekts
     * eingetragen werden.</p>
     */
    public List<User> findEmployeeCandidates() {
        return findAll()
                .stream()
                .filter(this::isAssignableUser)
                .toList();
    }

    /**
     * Erstellt einen Benutzer und speichert das Passwort ausschließlich als Hash.
     */
    @Transactional
    public User createUser(
            String username,
            String rawPassword,
            Role role,
            UserStatus status,
            boolean enabled,
            String notes,
            User currentUser
    ) {
        validateCanManageUsers(currentUser);
        validateRawPasswordForCreate(rawPassword);

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setStatus(status);
        user.setEnabled(enabled);
        user.setNotes(notes);

        return save(user);
    }

    /**
     * Aktualisiert einen Benutzer.
     *
     * <p>Ein neues Passwort wird nur gesetzt, wenn ein nicht leerer Wert
     * übergeben wurde.</p>
     */
    @Transactional
    public User updateUser(
            Long userId,
            String username,
            String rawPassword,
            Role role,
            UserStatus status,
            boolean enabled,
            String notes,
            User currentUser
    ) {
        validateCanManageUsers(currentUser);

        User user = getExistingUser(userId);

        validateSelfProtection(user, role, status, enabled, currentUser);
        validateLastAdminProtection(user, role);

        user.setUsername(username);
        user.setRole(role);
        user.setStatus(status);
        user.setEnabled(enabled);
        user.setNotes(notes);

        if (rawPassword != null && !rawPassword.isBlank()) {
            user.setPassword(passwordEncoder.encode(rawPassword));
        }

        return save(user);
    }

    /**
     * Speichert einen Benutzer mit fachlicher Validierung.
     *
     * <p>Das Passwort muss zu diesem Zeitpunkt bereits als Hash vorliegen.</p>
     */
    @Transactional
    public User save(User user) {
        validateUser(user);
        applyUserDefaults(user);

        String normalizedUsername = validateAndNormalizeUsername(user.getUsername());

        if (user.getId() == null) {
            validateUniqueUsernameForCreate(normalizedUsername);
        } else {
            validateUniqueUsernameForUpdate(normalizedUsername, user.getId());
        }

        user.setUsername(normalizedUsername);
        user.setNotes(normalizeOptionalText(user.getNotes()));

        return userRepository.save(user);
    }

    /**
     *Löscht einen Benutzer nur, wenn dadurch weder das eigene Konto noch das letzte
     * Admin-Konto oder bestehende Projektzuordnungen betroffen sind.
     *
     * <p>Aufgaben besitzen keine direkte Benutzerzuordnung mehr. Deshalb muss
     * beim Löschen nur noch geprüft werden, ob der Benutzer in Projekten als
     * Projektleitung oder Mitarbeitender eingetragen ist.</p>
     */
    @Transactional
    public void deleteUser(Long userId, User currentUser) {
        validateCanManageUsers(currentUser);

        User user = getExistingUser(userId);

        if (isSameUser(user, currentUser)) {
            throw new IllegalArgumentException("Der aktuell angemeldete Benutzer kann sich nicht selbst löschen.");
        }

        validateLastAdminProtection(user, null);
        validateUserIsNotAssignedToProjects(user);

        userRepository.delete(user);
    }

    public boolean canViewUsers(User user) {
        return hasValidUser(user);
    }

    public boolean canManageUsers(User user) {
        return hasValidUser(user) && user.getRole() == Role.ADMIN;
    }

    private User getExistingUser(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Die Benutzer-ID darf nicht null sein.");
        }

        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Der Benutzer wurde nicht gefunden."));
    }

    private void validateUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("Der Benutzer darf nicht null sein.");
        }

        validateAndNormalizeUsername(user.getUsername());

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new IllegalArgumentException("Das Passwort darf nicht leer sein.");
        }

        if (user.getRole() == null) {
            throw new IllegalArgumentException("Der Benutzer benötigt eine Rolle.");
        }
    }

    private void applyUserDefaults(User user) {
        if (user.getStatus() == null) {
            user.setStatus(UserStatus.AVAILABLE);
        }

        if (user.getStatus() == UserStatus.TERMINATED) {
            user.setEnabled(false);
        }
    }

    private String validateAndNormalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Der Benutzername darf nicht leer sein.");
        }

        return username.trim();
    }

    private void validateRawPasswordForCreate(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Beim Anlegen eines Benutzers muss ein Passwort angegeben werden.");
        }
    }

    private void validateUniqueUsernameForCreate(String username) {
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Es existiert bereits ein Benutzer mit diesem Benutzernamen.");
        }
    }

    private void validateUniqueUsernameForUpdate(String username, Long userId) {
        if (userRepository.existsByUsernameAndIdNot(username, userId)) {
            throw new IllegalArgumentException("Es existiert bereits ein anderer Benutzer mit diesem Benutzernamen.");
        }
    }

    private void validateCanManageUsers(User currentUser) {
        if (!canManageUsers(currentUser)) {
            throw new IllegalArgumentException("Diese Aktion darf nur von einem Admin ausgeführt werden.");
        }
    }

    /**
     * Verhindert, dass der angemeldete Admin sich selbst herabstuft oder sperrt.
     */
    private void validateSelfProtection(
            User editedUser,
            Role newRole,
            UserStatus newStatus,
            boolean enabled,
            User currentUser
    ) {
        if (!isSameUser(editedUser, currentUser)) {
            return;
        }

        if (newRole != Role.ADMIN) {
            throw new IllegalArgumentException("Der aktuell angemeldete Admin kann sich nicht selbst die Admin-Rolle entziehen.");
        }

        if (!enabled || newStatus == UserStatus.TERMINATED) {
            throw new IllegalArgumentException("Der aktuell angemeldete Admin kann den eigenen Login nicht deaktivieren.");
        }
    }

    /**
     * Stellt sicher, dass mindestens ein Admin-Konto erhalten bleibt.
     */
    private void validateLastAdminProtection(User user, Role newRole) {
        if (user.getRole() != Role.ADMIN) {
            return;
        }

        long adminCount = userRepository.countByRole(Role.ADMIN);

        if (adminCount <= 1 && newRole != Role.ADMIN) {
            throw new IllegalArgumentException("Der letzte vorhandene Admin darf nicht entfernt oder herabgestuft werden.");
        }
    }

    private void validateUserIsNotAssignedToProjects(User user) {
        if (projectRepository.existsByProjectLeads_IdOrEmployees_Id(user.getId(), user.getId())) {
            throw new IllegalArgumentException(
                    "Dieser Benutzer ist noch Projekten zugeordnet und kann daher nicht gelöscht werden. "
                            + "Setze den Status stattdessen auf „"
                            + UserStatus.TERMINATED.getDisplayName()
                            + "“."
            );
        }
    }

    private String normalizeOptionalSearchTerm(String searchTerm) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return null;
        }

        return searchTerm.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private Long parseSearchId(String searchTerm) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(searchTerm);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean isAssignableUser(User user) {
        return user != null
                && user.getId() != null
                && user.getRole() != null
                && user.isLoginAllowed();
    }

    private boolean hasValidUser(User user) {
        return user != null && user.getId() != null && user.getRole() != null;
    }

    private boolean isSameUser(User firstUser, User secondUser) {
        if (firstUser == null || secondUser == null) {
            return false;
        }

        if (firstUser.getId() == null || secondUser.getId() == null) {
            return false;
        }

        return firstUser.getId().equals(secondUser.getId());
    }
}