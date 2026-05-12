package de.antonhirsch.projektmanagementsystem.config;

import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.TenantStatus;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.entity.UserStatus;
import de.antonhirsch.projektmanagementsystem.service.ProjectService;
import de.antonhirsch.projektmanagementsystem.service.TaskService;
import de.antonhirsch.projektmanagementsystem.service.TenantService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Erstellt beim Anwendungsstart wiederholbare Demonstrationsdaten.
 *
 * <p>Die Daten sind bewusst so gewählt, dass Mandanten, Benutzerrollen,
 * Projektbeteiligungen, Berechtigungen sowie automatische Statusänderungen
 * direkt in der Anwendung getestet werden können.</p>
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final String DEFAULT_PASSWORD = "passwort";

    private static final String DEFAULT_TENANT_NAME = "Standardmandant";
    private static final String INTERNAL_TENANT_NAME = "Interner Mandant";

    private static final String ADMIN_USERNAME = "admin";
    private static final String PROJECT_LEAD_USERNAME = "projektleitung";
    private static final String SECOND_PROJECT_LEAD_USERNAME = "projektleitung2";
    private static final String EMPLOYEE_USERNAME = "mitarbeiter";
    private static final String SECOND_EMPLOYEE_USERNAME = "mitarbeiter2";

    private final TenantService tenantService;
    private final UserService userService;
    private final ProjectService projectService;
    private final TaskService taskService;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(
            TenantService tenantService,
            UserService userService,
            ProjectService projectService,
            TaskService taskService,
            PasswordEncoder passwordEncoder
    ) {
        this.tenantService = tenantService;
        this.userService = userService;
        this.projectService = projectService;
        this.taskService = taskService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Initialisiert Mandanten, Testbenutzer, Beispielprojekte und Beispielaufgaben.
     */
    @Override
    @Transactional
    public void run(String... args) {
        Tenant defaultTenant = createOrLoadTenant(DEFAULT_TENANT_NAME);
        Tenant internalTenant = createOrLoadTenant(INTERNAL_TENANT_NAME);

        User admin = createOrUpdateTestUser(ADMIN_USERNAME, Role.ADMIN);
        User projectLead = createOrUpdateTestUser(PROJECT_LEAD_USERNAME, Role.PROJECT_LEAD);
        User secondProjectLead = createOrUpdateTestUser(SECOND_PROJECT_LEAD_USERNAME, Role.PROJECT_LEAD);
        User employee = createOrUpdateTestUser(EMPLOYEE_USERNAME, Role.EMPLOYEE);
        User secondEmployee = createOrUpdateTestUser(SECOND_EMPLOYEE_USERNAME, Role.EMPLOYEE);

        createExampleProjectsIfNecessary(
                defaultTenant,
                internalTenant,
                admin,
                projectLead,
                secondProjectLead,
                employee,
                secondEmployee
        );
    }

    /**
     * Lädt einen Demo-Mandanten oder legt ihn neu an.
     */
    private Tenant createOrLoadTenant(String name) {
        return tenantService.findByName(name)
                .map(this::ensureTenantIsAvailable)
                .orElseGet(() -> tenantService.save(new Tenant(name)));
    }

    /**
     * Stellt sicher, dass Demo-Mandanten sichtbar und verwendbar bleiben.
     */
    private Tenant ensureTenantIsAvailable(Tenant tenant) {
        if (tenant.getStatus() != TenantStatus.AVAILABLE) {
            tenant.setStatus(TenantStatus.AVAILABLE);
            return tenantService.save(tenant);
        }

        return tenant;
    }

    /**
     * Erstellt oder aktualisiert einen Testbenutzer mit festem Standardpasswort.
     */
    private User createOrUpdateTestUser(String username, Role role) {
        return userService.findByUsername(username)
                .map(existingUser -> updateExistingTestUser(existingUser, role))
                .orElseGet(() -> userService.save(new User(
                        username,
                        passwordEncoder.encode(DEFAULT_PASSWORD),
                        role
                )));
    }

    /**
     * Stellt sicher, dass die Demo-Zugänge nach jedem Start funktionieren.
     */
    private User updateExistingTestUser(User user, Role role) {
        boolean changed = false;

        if (user.getRole() != role) {
            user.setRole(role);
            changed = true;
        }

        if (user.getStatus() != UserStatus.AVAILABLE) {
            user.setStatus(UserStatus.AVAILABLE);
            changed = true;
        }

        if (!user.isEnabled()) {
            user.setEnabled(true);
            changed = true;
        }

        if (user.getPassword() == null
                || user.getPassword().isBlank()
                || !passwordEncoder.matches(DEFAULT_PASSWORD, user.getPassword())) {
            user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
            changed = true;
        }

        if (changed) {
            return userService.save(user);
        }

        return user;
    }

    /**
     * Erstellt mehrere Beispielprojekte, falls diese noch nicht vorhanden sind.
     */
    private void createExampleProjectsIfNecessary(
            Tenant defaultTenant,
            Tenant internalTenant,
            User admin,
            User projectLead,
            User secondProjectLead,
            User employee,
            User secondEmployee
    ) {
        createActiveExampleProjectIfNecessary(defaultTenant, admin, projectLead, employee);
        createCompletedExampleProjectIfNecessary(defaultTenant, admin, secondProjectLead, secondEmployee);
        createProjectLeadCreatedExampleProjectIfNecessary(internalTenant, projectLead, secondEmployee);
        createDownwardAssignmentExampleProjectIfNecessary(internalTenant, admin, projectLead, secondProjectLead);
    }

    /**
     * Erstellt ein aktives Projekt mit Aufgaben in unterschiedlichen Status.
     */
    private void createActiveExampleProjectIfNecessary(
            Tenant tenant,
            User admin,
            User projectLead,
            User employee
    ) {
        String projectName = "Einführung Projektmanagementsystem";

        if (projectExists(tenant, projectName, admin)) {
            return;
        }

        Project project = projectService.createProject(
                projectName,
                "Beispielprojekt zur Demonstration der zentralen Funktionen der Anwendung.",
                ProjectStatus.ACTIVE,
                tenant,
                Set.of(projectLead),
                Set.of(employee),
                admin
        );

        createDemoTask(
                project,
                "Anforderungen prüfen",
                "Die Anforderungen der Fallstudie werden geprüft und in die Projektstruktur übertragen.",
                TaskStatus.DONE,
                admin
        );

        createDemoTask(
                project,
                "Datenmodell umsetzen",
                "Die zentralen Entities für Mandanten, Benutzer, Projekte und Aufgaben werden erstellt.",
                TaskStatus.IN_PROGRESS,
                admin
        );

        createDemoTask(
                project,
                "Login vorbereiten",
                "Die Login-Seite und die Sicherheitskonfiguration werden vorbereitet.",
                TaskStatus.IN_PROGRESS,
                admin
        );

        createDemoTask(
                project,
                "Projektübersicht gestalten",
                "Eine Vaadin-View für die Anzeige berechtigter Projekte wird umgesetzt.",
                TaskStatus.OPEN,
                admin
        );
    }

    /**
     * Erstellt ein Projekt, das durch erledigte Aufgaben automatisch abgeschlossen wird.
     */
    private void createCompletedExampleProjectIfNecessary(
            Tenant tenant,
            User admin,
            User projectLead,
            User employee
    ) {
        String projectName = "Abgeschlossenes Beispielprojekt";

        if (projectExists(tenant, projectName, admin)) {
            return;
        }

        Project project = projectService.createProject(
                projectName,
                "Dieses Projekt zeigt die automatische Kopplung zwischen erledigten Aufgaben und Projektabschluss.",
                ProjectStatus.ACTIVE,
                tenant,
                Set.of(projectLead),
                Set.of(employee),
                admin
        );

        createDemoTask(
                project,
                "Grundstruktur anlegen",
                "Die grundlegende Projektstruktur wurde erstellt.",
                TaskStatus.DONE,
                admin
        );

        createDemoTask(
                project,
                "Abschluss prüfen",
                "Alle Aufgaben sind erledigt, wodurch das Projekt automatisch abgeschlossen wird.",
                TaskStatus.DONE,
                admin
        );
    }

    /**
     * Erstellt ein Projekt über eine Projektleitung.
     *
     * <p>Die Projektleitung wird vom ProjectService automatisch als einzige
     * Projektleitung dieses Projekts eingetragen.</p>
     */
    private void createProjectLeadCreatedExampleProjectIfNecessary(
            Tenant tenant,
            User projectLead,
            User employee
    ) {
        String projectName = "Projekt der Projektleitung";

        if (projectExists(tenant, projectName, projectLead)) {
            return;
        }

        Project project = projectService.createProject(
                projectName,
                "Dieses Projekt wurde fachlich durch eine Projektleitung angelegt.",
                ProjectStatus.ACTIVE,
                tenant,
                Set.of(),
                Set.of(employee),
                projectLead
        );

        createDemoTask(
                project,
                "Projektinhalt vorbereiten",
                "Eine Projektleitung darf Aufgaben in beteiligten Projekten erstellen.",
                TaskStatus.OPEN,
                projectLead
        );

        createDemoTask(
                project,
                "Mitarbeit vorbereiten",
                "Ein beteiligter Mitarbeitender darf später Aufgaben in diesem Projekt bearbeiten.",
                TaskStatus.IN_PROGRESS,
                projectLead
        );
    }

    /**
     * Erstellt ein Projekt, das die Einteilung nach unten demonstriert.
     */
    private void createDownwardAssignmentExampleProjectIfNecessary(
            Tenant tenant,
            User admin,
            User projectLead,
            User employeeProjectLead
    ) {
        String projectName = "Einteilung nach unten";

        if (projectExists(tenant, projectName, admin)) {
            return;
        }

        Project project = projectService.createProject(
                projectName,
                "Dieses Projekt zeigt, dass höher berechtigte Benutzer auch als Mitarbeitende eingeteilt werden können.",
                ProjectStatus.ACTIVE,
                tenant,
                Set.of(admin),
                Set.of(projectLead, employeeProjectLead),
                admin
        );

        createDemoTask(
                project,
                "Rollenzuordnung prüfen",
                "Admin ist Projektleitung; Projektleitungen sind in diesem Projekt als Mitarbeitende eingetragen.",
                TaskStatus.OPEN,
                admin
        );
    }

    /**
     * Erstellt eine Aufgabe und setzt anschließend den gewünschten Demo-Status.
     *
     * <p>Neue Aufgaben starten gemäß Fachregel immer offen. Der gewünschte
     * Demonstrationsstatus wird deshalb bewusst über die Statusfunktion gesetzt.</p>
     */
    private void createDemoTask(
            Project project,
            String title,
            String description,
            TaskStatus targetStatus,
            User currentUser
    ) {
        Task task = taskService.createTask(
                title,
                description,
                null,
                project,
                currentUser
        );

        if (targetStatus != null && targetStatus != TaskStatus.OPEN) {
            taskService.updateStatus(task.getId(), targetStatus, currentUser);
        }
    }

    /**
     * Prüft, ob ein Projekt mit gleichem Namen im Mandanten bereits existiert.
     */
    private boolean projectExists(Tenant tenant, String projectName, User currentUser) {
        if (tenant == null || tenant.getId() == null || projectName == null || projectName.isBlank()) {
            return false;
        }

        String normalizedProjectName = projectName.trim();

        return projectService.findVisibleProjectsForUser(
                        currentUser,
                        normalizedProjectName,
                        null,
                        tenant.getId(),
                        null,
                        null
                )
                .stream()
                .anyMatch(project -> project.getName() != null
                        && project.getName().trim().equalsIgnoreCase(normalizedProjectName));
    }
}