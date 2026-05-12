package de.antonhirsch.projektmanagementsystem.service;

import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.repository.ProjectRepository;
import de.antonhirsch.projektmanagementsystem.repository.TaskRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Bündelt die fachliche Projektverwaltung inklusive Sichtbarkeit,
 * Bearbeitung, Statuswechseln und projektbezogener Berechtigungen.
 *
 * <p>Admins dürfen Projekte vollständig verwalten. Projektleitungen sehen alle
 * Projekte, dürfen konkrete Verwaltungsaktionen aber nur für Projekte ausführen,
 * in denen sie selbst Projektleitung sind. Mitarbeitende sehen nur Projekte,
 * in denen sie beteiligt sind.</p>
 */
@Service
@Transactional(readOnly = true)
public class ProjectService {

    private static final Sort DEFAULT_PROJECT_SORT =
            Sort.by(Sort.Direction.ASC, "name");

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;

    public ProjectService(
            ProjectRepository projectRepository,
            TaskRepository taskRepository
    ) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
    }

    public Optional<Project> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }

        return projectRepository.findById(id);
    }

    /**
     * Lädt ein Projekt nur, wenn der aktuelle Benutzer es sehen darf.
     */
    public Optional<Project> findVisibleProjectById(Long projectId, User currentUser) {
        return findById(projectId)
                .filter(project -> canViewProject(project, currentUser));
    }

    /**
     * Liefert die Projekte, die der aktuelle Benutzer sehen darf.
     *
     * <p>Die Methode übernimmt die fachliche Filterung und Sichtbarkeitsprüfung.
     * Die konkrete Sortierung für die Darstellung kann anschließend in der View erfolgen.</p>
     */
    public List<Project> findVisibleProjectsForUser(
            User currentUser,
            String searchTerm,
            ProjectStatus status,
            Long tenantId,
            Long projectLeadId,
            Long employeeId
    ) {
        if (!hasValidUser(currentUser)) {
            return List.of();
        }

        List<Project> projects = projectRepository.findFilteredProjects(
                        status,
                        tenantId,
                        projectLeadId,
                        employeeId,
                        DEFAULT_PROJECT_SORT
                )
                .stream()
                .filter(project -> canViewProject(project, currentUser))
                .toList();

        return filterProjectsBySearchTerm(projects, searchTerm);
    }

    /**
     * Erstellt ein neues aktives Projekt.
     *
     * <p>Der übergebene Status wird bewusst ignoriert, weil neue Projekte
     * gemäß Fachregel immer aktiv starten. Admins dürfen Projektleitungen frei
     * setzen. Projektleitungen werden beim Anlegen automatisch selbst als
     * Projektleitung eingetragen.</p>
     */
    @Transactional
    public Project createProject(
            String name,
            String description,
            ProjectStatus ignoredStatus,
            Tenant tenant,
            Set<User> projectLeads,
            Set<User> employees,
            User currentUser
    ) {
        validateCanCreateProject(currentUser);

        String normalizedName = validateAndNormalizeProjectName(name);

        validateSavedTenant(tenant);
        validateUniqueProjectNameForCreate(tenant.getId(), normalizedName);

        Set<User> safeProjectLeads = resolveProjectLeadsForCreate(projectLeads, currentUser);
        Set<User> safeEmployees = copyUsers(employees);

        validateAtLeastOneProjectLead(safeProjectLeads);
        validateProjectLeadCandidates(safeProjectLeads);
        validateEmployeeCandidates(safeEmployees);
        validateNoUserIsProjectLeadAndEmployee(safeProjectLeads, safeEmployees);

        Project project = new Project();
        project.setName(normalizedName);
        project.setDescription(normalizeOptionalText(description));
        project.setStatus(ProjectStatus.ACTIVE);
        project.setTenant(tenant);
        project.setProjectLeads(safeProjectLeads);
        project.setEmployees(safeEmployees);

        return projectRepository.save(project);
    }

    /**
     * Aktualisiert ein Projekt mit vollständigem Parametersatz.
     *
     * <p>Admins dürfen Projektleitungen und Mitarbeitende frei verwalten.
     * Projektleitungen dürfen eigene Projekte bearbeiten, die bestehenden
     * Projektleitungen dabei aber nicht verändern.</p>
     */
    @Transactional
    public Project updateProject(
            Long projectId,
            String name,
            String description,
            ProjectStatus status,
            Tenant tenant,
            Set<User> projectLeads,
            Set<User> employees,
            User currentUser
    ) {
        Project project = getExistingProject(projectId);

        validateCanManageProject(project, currentUser);

        String normalizedName = validateAndNormalizeProjectName(name);

        validateSavedTenant(tenant);
        validateUniqueProjectNameForUpdate(tenant.getId(), normalizedName, project.getId());

        Set<User> safeProjectLeads = resolveProjectLeadsForUpdate(project, projectLeads, currentUser);
        Set<User> safeEmployees = copyUsers(employees);

        validateAtLeastOneProjectLead(safeProjectLeads);
        validateProjectLeadCandidates(safeProjectLeads);
        validateEmployeeCandidates(safeEmployees);
        validateNoUserIsProjectLeadAndEmployee(safeProjectLeads, safeEmployees);

        ProjectStatus statusToSave = status != null
                ? status
                : project.getStatus();

        project.setName(normalizedName);
        project.setDescription(normalizeOptionalText(description));
        project.setStatus(statusToSave);
        project.setTenant(tenant);
        project.setProjectLeads(safeProjectLeads);
        project.setEmployees(safeEmployees);

        return projectRepository.save(project);
    }

    /**
     * Archiviert ein Projekt, ohne es aus der Datenbank zu löschen.
     */
    @Transactional
    public Project archiveProject(Long projectId, User currentUser) {
        Project project = getExistingProject(projectId);

        validateCanChangeStatus(project, currentUser);

        project.archive();

        return projectRepository.save(project);
    }

    /**
     * Reaktiviert ein archiviertes Projekt.
     *
     * <p>Diese Aktion ist bewusst auf Admins beschränkt, damit archivierte Projekte
     * nicht versehentlich durch Projektleitungen wieder in den aktiven Bestand
     * zurückgeführt werden.</p>
     */
    @Transactional
    public Project activateProject(Long projectId, User currentUser) {
        Project project = getExistingProject(projectId);

        validateCanActivateProject(project, currentUser);

        project.activate();

        return projectRepository.save(project);
    }

    /**
     * Schließt ein Projekt ab und markiert alle zugehörigen Aufgaben als erledigt.
     */
    @Transactional
    public Project completeProject(Long projectId, User currentUser) {
        Project project = getExistingProject(projectId);

        validateCanChangeStatus(project, currentUser);

        completeTasksForProject(project.getId());
        project.complete();

        return projectRepository.save(project);
    }

    /**
     * Löscht ein Projekt und entfernt vorher die zugehörigen Aufgaben.
     */
    @Transactional
    public void deleteProject(Long projectId, User currentUser) {
        Project project = getExistingProject(projectId);

        validateCanDeleteProject(project, currentUser);

        deleteTasksForProject(project.getId());
        projectRepository.delete(project);
    }

    /**
     * Prüft, ob ein Benutzer grundsätzlich Projektverwaltungsfunktionen nutzen darf.
     */
    public boolean canManageProjects(User user) {
        return hasValidUser(user)
                && (user.getRole() == Role.ADMIN || user.getRole() == Role.PROJECT_LEAD);
    }

    /**
     * Prüft, ob ein Benutzer neue Projekte anlegen darf.
     */
    public boolean canCreateProject(User user) {
        return canManageProjects(user);
    }

    /**
     * Prüft, ob ein Benutzer ein Projekt sehen darf.
     */
    public boolean canViewProject(Project project, User user) {
        if (project == null || !hasValidUser(user)) {
            return false;
        }

        if (user.getRole() == Role.ADMIN || user.getRole() == Role.PROJECT_LEAD) {
            return true;
        }

        return project.isEmployee(user);
    }

    public boolean canEditBasicProjectData(Project project, User user) {
        return canManageProject(project, user);
    }

    /**
     * Prüft, ob ein Benutzer den Status eines nicht archivierten Projekts ändern darf.
     */
    public boolean canChangeStatus(Project project, User user) {
        return project != null
                && project.getStatus() != ProjectStatus.ARCHIVED
                && canManageProject(project, user);
    }

    /**
     * Prüft, ob ein archiviertes Projekt reaktiviert werden darf.
     */
    public boolean canActivateProject(Project project, User user) {
        return project != null
                && hasValidUser(user)
                && user.getRole() == Role.ADMIN
                && project.getStatus() == ProjectStatus.ARCHIVED;
    }

    /**
     * Prüft, ob ein Benutzer ein Projekt verwalten darf.
     */
    public boolean canManageProject(Project project, User user) {
        if (project == null || !hasValidUser(user)) {
            return false;
        }

        if (user.getRole() == Role.ADMIN) {
            return true;
        }

        return user.getRole() == Role.PROJECT_LEAD && project.isProjectLead(user);
    }

    /**
     * Prüft, ob ein Benutzer ein Projekt löschen darf.
     */
    public boolean canDeleteProject(Project project, User user) {
        return canManageProject(project, user);
    }

    private Project getExistingProject(Long projectId) {
        if (projectId == null) {
            throw new IllegalArgumentException("Die Projekt-ID darf nicht null sein.");
        }

        return projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Das Projekt wurde nicht gefunden."));
    }

    private void completeTasksForProject(Long projectId) {
        if (projectId == null) {
            return;
        }

        List<Task> projectTasks = taskRepository.findByProjectId(projectId);

        if (projectTasks.isEmpty()) {
            return;
        }

        for (Task task : projectTasks) {
            task.setStatus(TaskStatus.DONE);
        }

        taskRepository.saveAll(projectTasks);
    }

    private void deleteTasksForProject(Long projectId) {
        if (projectId == null) {
            return;
        }

        List<Task> projectTasks = taskRepository.findByProjectId(projectId);

        if (projectTasks.isEmpty()) {
            return;
        }

        taskRepository.deleteAll(projectTasks);
        taskRepository.flush();
    }

    private void validateCanCreateProject(User user) {
        if (!canCreateProject(user)) {
            throw new IllegalArgumentException(
                    "Diese Aktion darf nur von einem Admin oder einer Projektleitung ausgeführt werden."
            );
        }
    }

    private void validateCanManageProject(Project project, User user) {
        if (!canManageProject(project, user)) {
            throw new IllegalArgumentException("Der aktuelle Benutzer darf dieses Projekt nicht verwalten.");
        }
    }

    private void validateCanChangeStatus(Project project, User user) {
        if (!canChangeStatus(project, user)) {
            throw new IllegalArgumentException("Der aktuelle Benutzer darf den Projektstatus nicht ändern.");
        }
    }

    private void validateCanActivateProject(Project project, User user) {
        if (!canActivateProject(project, user)) {
            throw new IllegalArgumentException("Nur Admins dürfen archivierte Projekte reaktivieren.");
        }
    }

    private void validateCanDeleteProject(Project project, User user) {
        if (!canDeleteProject(project, user)) {
            throw new IllegalArgumentException("Der aktuelle Benutzer darf dieses Projekt nicht löschen.");
        }
    }

    private void validateSavedTenant(Tenant tenant) {
        if (tenant == null || tenant.getId() == null) {
            throw new IllegalArgumentException("Das Projekt benötigt einen gespeicherten Mandanten.");
        }
    }

    private String validateAndNormalizeProjectName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Der Projektname darf nicht leer sein.");
        }

        return name.trim();
    }

    private void validateUniqueProjectNameForCreate(Long tenantId, String name) {
        if (projectRepository.existsByTenantIdAndName(tenantId, name)) {
            throw new IllegalArgumentException("In diesem Mandanten existiert bereits ein Projekt mit diesem Namen.");
        }
    }

    private void validateUniqueProjectNameForUpdate(Long tenantId, String name, Long projectId) {
        if (projectRepository.existsByTenantIdAndNameAndIdNot(tenantId, name, projectId)) {
            throw new IllegalArgumentException("In diesem Mandanten existiert bereits ein anderes Projekt mit diesem Namen.");
        }
    }

    private void validateAtLeastOneProjectLead(Set<User> projectLeads) {
        if (projectLeads == null || projectLeads.isEmpty()) {
            throw new IllegalArgumentException("Ein Projekt benötigt mindestens eine Projektleitung.");
        }
    }

    /**
     * Prüft, ob alle Projektleitungen zulässige Benutzer sind.
     *
     * <p>Admins dürfen ebenfalls als Projektleitung eines konkreten Projekts
     * eingetragen werden. Mitarbeitende werden hier nicht erlaubt, weil das eine
     * Einteilung nach oben wäre.</p>
     */
    private void validateProjectLeadCandidates(Set<User> projectLeads) {
        if (projectLeads == null) {
            return;
        }

        for (User user : projectLeads) {
            if (!isSavedUser(user) || !isAllowedProjectLeadRole(user.getRole())) {
                throw new IllegalArgumentException(
                        "Projektleitungen müssen die Rolle Admin oder Projektleitung besitzen."
                );
            }
        }
    }

    /**
     * Prüft, ob alle Mitarbeitenden zulässige Benutzer sind.
     */
    private void validateEmployeeCandidates(Set<User> employees) {
        if (employees == null) {
            return;
        }

        for (User user : employees) {
            if (!isSavedUser(user)) {
                throw new IllegalArgumentException("Mitarbeitende müssen gespeicherte Benutzer sein.");
            }
        }
    }

    /**
     * Verhindert doppelte fachliche Zuordnungen innerhalb desselben Projekts.
     */
    private void validateNoUserIsProjectLeadAndEmployee(Set<User> projectLeads, Set<User> employees) {
        if (projectLeads == null || employees == null) {
            return;
        }

        for (User projectLead : projectLeads) {
            for (User employee : employees) {
                if (isSameUser(projectLead, employee)) {
                    throw new IllegalArgumentException(
                            "Ein Benutzer darf in demselben Projekt nicht gleichzeitig Projektleitung und Mitarbeitender sein."
                    );
                }
            }
        }
    }

    private List<Project> filterProjectsBySearchTerm(List<Project> projects, String searchTerm) {
        String normalizedSearchTerm = normalizeOptionalSearchTerm(searchTerm);

        if (normalizedSearchTerm == null) {
            return projects;
        }

        return projects.stream()
                .filter(project -> projectMatchesSearchTerm(project, normalizedSearchTerm))
                .toList();
    }

    private boolean projectMatchesSearchTerm(Project project, String normalizedSearchTerm) {
        if (project == null) {
            return false;
        }

        boolean idMatches = project.getId() != null
                && project.getId().toString().contains(normalizedSearchTerm);

        boolean nameMatches = project.getName() != null
                && project.getName().toLowerCase(Locale.ROOT).contains(normalizedSearchTerm);

        return idMatches || nameMatches;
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

    /**
     * Legt fest, welche Projektleitungen beim Erstellen übernommen werden.
     */
    private Set<User> resolveProjectLeadsForCreate(Set<User> requestedProjectLeads, User currentUser) {
        if (currentUser.getRole() == Role.ADMIN) {
            return copyUsers(requestedProjectLeads);
        }

        Set<User> resolvedProjectLeads = new HashSet<>();
        resolvedProjectLeads.add(currentUser);
        return resolvedProjectLeads;
    }

    /**
     * Legt fest, welche Projektleitungen beim Bearbeiten erhalten oder übernommen werden.
     */
    private Set<User> resolveProjectLeadsForUpdate(
            Project project,
            Set<User> requestedProjectLeads,
            User currentUser
    ) {
        if (currentUser.getRole() == Role.ADMIN) {
            return copyUsers(requestedProjectLeads);
        }

        return copyUsers(project.getProjectLeads());
    }

    private Set<User> copyUsers(Set<User> users) {
        if (users == null) {
            return new HashSet<>();
        }

        return new HashSet<>(users);
    }

    private boolean hasValidUser(User user) {
        return user != null && user.getId() != null && user.getRole() != null;
    }

    private boolean isAllowedProjectLeadRole(Role role) {
        return role == Role.ADMIN || role == Role.PROJECT_LEAD;
    }

    private boolean isSavedUser(User user) {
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