package de.antonhirsch.projektmanagementsystem.service;

import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.repository.ProjectRepository;
import de.antonhirsch.projektmanagementsystem.repository.TaskRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Bündelt die fachliche Aufgabenverwaltung inklusive Sichtbarkeit,
 * Bearbeitung, Statuswechseln und Fortschrittsberechnung.
 *
 * <p>Aufgaben gehören immer genau zu einem Projekt. Eigene Verantwortliche oder
 * Beteiligte werden an Aufgaben nicht gespeichert. Sichtbarkeit und
 * Bearbeitungsrechte ergeben sich stattdessen aus der Beteiligung am
 * jeweiligen Projekt.</p>
 */
@Service
@Transactional(readOnly = true)
public class TaskService {

    private static final Sort DEFAULT_TASK_SORT =
            Sort.by(Sort.Direction.ASC, "title");

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;

    public TaskService(
            TaskRepository taskRepository,
            ProjectRepository projectRepository
    ) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
    }

    public Optional<Task> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }

        return taskRepository.findById(id);
    }

    /**
     * Lädt eine Aufgabe nur, wenn der aktuelle Benutzer sie sehen darf.
     *
     * <p>Diese Prüfung schützt auch direkte URL-Aufrufe einzelner Aufgaben.</p>
     */
    public Optional<Task> findVisibleTaskById(Long taskId, User currentUser) {
        return findById(taskId)
                .filter(task -> canViewTask(task, currentUser));
    }

    /**
     * Liefert Aufgaben, die der aktuelle Benutzer sehen darf.
     *
     * <p>Admins und Projektleitungen sehen alle Aufgaben. Mitarbeitende sehen
     * ausschließlich Aufgaben aus Projekten, in denen sie als Mitarbeitende
     * eingetragen sind.</p>
     */
    public List<Task> findVisibleTasksForUser(
            User currentUser,
            String searchTerm,
            Long tenantId,
            Long projectId,
            TaskStatus status
    ) {
        if (!hasValidUser(currentUser)) {
            return List.of();
        }

        String normalizedSearchTerm = normalizeOptionalSearchTerm(searchTerm);

        return loadVisibleTasksForRole(currentUser)
                .stream()
                .filter(task -> canViewTask(task, currentUser))
                .filter(task -> taskMatchesSearchTerm(task, normalizedSearchTerm))
                .filter(task -> matchesTenantFilter(task, tenantId))
                .filter(task -> matchesProjectFilter(task, projectId))
                .filter(task -> status == null || task.getStatus() == status)
                .sorted(Comparator.comparing(
                        this::safeTaskTitle,
                        String.CASE_INSENSITIVE_ORDER
                ))
                .toList();
    }

    /**
     * Liefert die sichtbaren Aufgaben eines bestimmten Projekts.
     *
     * <p>Die Methode wird vor allem für Projektdetailseiten verwendet. Die
     * Berechtigungsprüfung bleibt bewusst im Service, damit die View keine
     * eigene Sichtbarkeitslogik nachbauen muss.</p>
     */
    public List<Task> findVisibleTasksForProject(Long projectId, User currentUser) {
        if (projectId == null || !hasValidUser(currentUser)) {
            return List.of();
        }

        return taskRepository.findByProjectId(projectId)
                .stream()
                .filter(task -> canViewTask(task, currentUser))
                .sorted(Comparator
                        .comparingInt((Task task) -> getTaskStatusSortValue(task.getStatus()))
                        .thenComparing(this::safeTaskTitle, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Erstellt eine neue Aufgabe.
     *
     * <p>Der übergebene Status wird bewusst ignoriert, weil neue Aufgaben
     * gemäß Fachregel immer im Status OFFEN starten.</p>
     */
    @Transactional
    public Task createTask(
            String title,
            String description,
            TaskStatus ignoredStatus,
            Project project,
            User currentUser
    ) {
        validateCanManageTasksInProject(project, currentUser);

        Task task = new Task();
        task.setTitle(title);
        task.setDescription(normalizeOptionalText(description));
        task.setStatus(TaskStatus.OPEN);
        task.setProject(project);

        Task savedTask = save(task);

        synchronizeProjectStatusByTasks(savedTask.getProject().getId());

        return savedTask;
    }

    /**
     * Bearbeitet die Grunddaten einer Aufgabe.
     *
     * <p>Statusänderungen können separat über updateStatus ausgeführt werden.
     * Beim Wechsel des Projekts werden sowohl das alte als auch das neue Projekt
     * erneut mit ihren Aufgaben synchronisiert.</p>
     */
    @Transactional
    public Task updateTask(
            Long taskId,
            String title,
            String description,
            TaskStatus ignoredStatus,
            Project project,
            User currentUser
    ) {
        Task task = getExistingTask(taskId);

        validateCanManageTask(task, currentUser);
        validateCanChangeTaskProjectAssignment(task, project, currentUser);
        validateCanManageTasksInProject(project, currentUser);

        Long oldProjectId = task.getProject() != null
                ? task.getProject().getId()
                : null;

        Long newProjectId = project != null
                ? project.getId()
                : null;

        TaskStatus statusToKeep = task.getStatus() != null
                ? task.getStatus()
                : TaskStatus.OPEN;

        task.setTitle(title);
        task.setDescription(normalizeOptionalText(description));
        task.setStatus(statusToKeep);
        task.setProject(project);

        Task savedTask = save(task);

        synchronizeProjectStatusByTasks(newProjectId);

        if (oldProjectId != null && !Objects.equals(oldProjectId, newProjectId)) {
            synchronizeProjectStatusByTasks(oldProjectId);
        }

        return savedTask;
    }

    /**
     * Ändert den Status einer Aufgabe und synchronisiert anschließend den Projektstatus.
     */
    @Transactional
    public Task updateStatus(Long taskId, TaskStatus status, User currentUser) {
        if (status == null) {
            throw new IllegalArgumentException("Der Aufgabenstatus darf nicht null sein.");
        }

        Task task = getExistingTask(taskId);

        validateCanManageTask(task, currentUser);

        task.setStatus(status);

        Task savedTask = save(task);

        synchronizeProjectStatusByTasks(savedTask.getProject().getId());

        return savedTask;
    }

    /**
     * Speichert eine Aufgabe mit fachlicher Validierung, aber ohne eigene Benutzerprüfung.
     */
    @Transactional
    public Task save(Task task) {
        validateTask(task);

        task.setTitle(task.getTitle().trim());
        task.setDescription(normalizeOptionalText(task.getDescription()));

        if (task.getStatus() == null) {
            task.setStatus(TaskStatus.OPEN);
        }

        return taskRepository.save(task);
    }

    /**
     * Löscht eine Aufgabe und synchronisiert danach den Status des zugehörigen Projekts.
     */
    @Transactional
    public void deleteTask(Long taskId, User currentUser) {
        Task task = getExistingTask(taskId);

        validateCanManageTask(task, currentUser);

        Long projectId = task.getProject() != null
                ? task.getProject().getId()
                : null;

        taskRepository.delete(task);
        taskRepository.flush();

        synchronizeProjectStatusByTasks(projectId);
    }

    /**
     * Berechnet den prozentualen Fortschritt eines Projekts anhand erledigter Aufgaben.
     */
    public double calculateProgressPercentage(Long projectId) {
        if (projectId == null) {
            return 0.0;
        }

        long totalTasks = taskRepository.countByProjectId(projectId);

        if (totalTasks == 0) {
            return 0.0;
        }

        long completedTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.DONE);
        double rawPercentage = (double) completedTasks / totalTasks * 100;

        return BigDecimal.valueOf(rawPercentage)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    public boolean hasTasks(Long projectId) {
        return projectId != null && taskRepository.countByProjectId(projectId) > 0;
    }

    public String formatProjectProgress(Long projectId) {
        if (!hasTasks(projectId)) {
            return "n.d.";
        }

        return String.format(Locale.GERMANY, "%.1f %%", calculateProgressPercentage(projectId));
    }

    public long countProjectTasks(Long projectId, ProjectTaskCountMode countMode) {
        if (projectId == null) {
            return 0;
        }

        ProjectTaskCountMode safeCountMode = countMode != null
                ? countMode
                : ProjectTaskCountMode.TOTAL;

        return switch (safeCountMode) {
            case TOTAL -> taskRepository.countByProjectId(projectId);
            case IN_PROGRESS -> taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.IN_PROGRESS);
            case DONE -> taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.DONE);
        };
    }

    /**
     * Prüft, ob ein Benutzer eine Aufgabe sehen darf.
     */
    public boolean canViewTask(Task task, User currentUser) {
        if (task == null || !hasValidUser(currentUser)) {
            return false;
        }

        if (currentUser.getRole() == Role.ADMIN || currentUser.getRole() == Role.PROJECT_LEAD) {
            return true;
        }

        return currentUser.getRole() == Role.EMPLOYEE
                && task.getProject() != null
                && task.getProject().isEmployee(currentUser);
    }

    /**
     * Prüft, ob ein Benutzer eine konkrete Aufgabe bearbeiten darf.
     */
    public boolean canManageTask(Task task, User currentUser) {
        if (task == null || task.getProject() == null) {
            return false;
        }

        return canManageTasksInProject(task.getProject(), currentUser);
    }

    /**
     * Prüft, ob ein Benutzer die Projektzuordnung einer bestehenden Aufgabe ändern darf.
     */
    public boolean canChangeTaskProject(Task task, User currentUser) {
        if (task == null || !hasValidUser(currentUser)) {
            return false;
        }

        if (currentUser.getRole() == Role.ADMIN) {
            return true;
        }

        return currentUser.getRole() == Role.PROJECT_LEAD
                && canManageTask(task, currentUser);
    }

    /**
     * Prüft, ob ein Benutzer Aufgaben innerhalb eines Projekts verwalten darf.
     *
     * <p>Admins dürfen Aufgaben unabhängig von eigener Projektbeteiligung verwalten.
     * Projektleitungen und Mitarbeitende dürfen Aufgaben verwalten, wenn sie am
     * Projekt beteiligt sind. Archivierte Projekte sind für Nicht-Admins gesperrt.</p>
     */
    public boolean canManageTasksInProject(Project project, User currentUser) {
        if (project == null || project.getId() == null || !hasValidUser(currentUser)) {
            return false;
        }

        if (currentUser.getRole() == Role.ADMIN) {
            return true;
        }

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            return false;
        }

        if (currentUser.getRole() == Role.PROJECT_LEAD || currentUser.getRole() == Role.EMPLOYEE) {
            return isInvolvedInProject(project, currentUser);
        }

        return false;
    }

    private Task getExistingTask(Long taskId) {
        if (taskId == null) {
            throw new IllegalArgumentException("Die Aufgaben-ID darf nicht null sein.");
        }

        return taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("Die Aufgabe wurde nicht gefunden."));
    }

    /**
     * Lädt die fachlich sichtbaren Aufgaben abhängig von der Rolle des Benutzers.
     */
    private List<Task> loadVisibleTasksForRole(User currentUser) {
        if (currentUser.getRole() == Role.ADMIN || currentUser.getRole() == Role.PROJECT_LEAD) {
            return taskRepository.findAllWithDetails(DEFAULT_TASK_SORT);
        }

        if (currentUser.getRole() == Role.EMPLOYEE) {
            return taskRepository.findVisibleTasksForEmployee(currentUser.getId(), DEFAULT_TASK_SORT);
        }

        return List.of();
    }

    /**
     * Synchronisiert den Projektstatus anhand der vorhandenen Aufgaben.
     *
     * <p>Ein Projekt mit mindestens einer Aufgabe gilt als abgeschlossen, sobald
     * alle Aufgaben erledigt sind. Sobald mindestens eine Aufgabe nicht erledigt ist,
     * wird das Projekt wieder aktiv. Archivierte Projekte werden nicht automatisch
     * verändert.</p>
     */
    private void synchronizeProjectStatusByTasks(Long projectId) {
        if (projectId == null) {
            return;
        }

        Project project = projectRepository.findById(projectId).orElse(null);

        if (project == null || project.getStatus() == ProjectStatus.ARCHIVED) {
            return;
        }

        long totalTasks = taskRepository.countByProjectId(projectId);
        long completedTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.DONE);

        if (totalTasks > 0 && totalTasks == completedTasks) {
            project.complete();
        } else {
            project.setStatus(ProjectStatus.ACTIVE);
        }

        projectRepository.save(project);
    }

    private void validateTask(Task task) {
        if (task == null) {
            throw new IllegalArgumentException("Die Aufgabe darf nicht null sein.");
        }

        if (task.getTitle() == null || task.getTitle().isBlank()) {
            throw new IllegalArgumentException("Der Aufgabenname darf nicht leer sein.");
        }

        if (task.getProject() == null || task.getProject().getId() == null) {
            throw new IllegalArgumentException("Eine Aufgabe muss einem gespeicherten Projekt zugeordnet sein.");
        }
    }

    private void validateCanManageTask(Task task, User currentUser) {
        if (!canManageTask(task, currentUser)) {
            throw new IllegalArgumentException("Der aktuelle Benutzer darf diese Aufgabe nicht bearbeiten.");
        }
    }

    private void validateCanManageTasksInProject(Project project, User currentUser) {
        if (!canManageTasksInProject(project, currentUser)) {
            throw new IllegalArgumentException(
                    "Der aktuelle Benutzer darf in diesem Projekt keine Aufgaben bearbeiten."
            );
        }
    }

    /**
     * Verhindert, dass Mitarbeitende bestehende Aufgaben in andere Projekte verschieben.
     */
    private void validateCanChangeTaskProjectAssignment(
            Task existingTask,
            Project targetProject,
            User currentUser
    ) {
        Long currentProjectId = existingTask.getProject() != null
                ? existingTask.getProject().getId()
                : null;

        Long targetProjectId = targetProject != null
                ? targetProject.getId()
                : null;

        if (Objects.equals(currentProjectId, targetProjectId)) {
            return;
        }

        if (!canChangeTaskProject(existingTask, currentUser)) {
            throw new IllegalArgumentException(
                    "Der aktuelle Benutzer darf die Projektzuordnung dieser Aufgabe nicht ändern."
            );
        }
    }

    private boolean matchesTenantFilter(Task task, Long tenantId) {
        if (tenantId == null) {
            return true;
        }

        return task != null
                && task.getProject() != null
                && task.getProject().getTenant() != null
                && Objects.equals(task.getProject().getTenant().getId(), tenantId);
    }

    private boolean matchesProjectFilter(Task task, Long projectId) {
        if (projectId == null) {
            return true;
        }

        return task != null
                && task.getProject() != null
                && Objects.equals(task.getProject().getId(), projectId);
    }

    private boolean taskMatchesSearchTerm(Task task, String normalizedSearchTerm) {
        if (normalizedSearchTerm == null) {
            return true;
        }

        if (task == null) {
            return false;
        }

        boolean idMatches = task.getId() != null
                && task.getId().toString().contains(normalizedSearchTerm);

        boolean titleMatches = task.getTitle() != null
                && task.getTitle().toLowerCase(Locale.ROOT).contains(normalizedSearchTerm);

        boolean projectMatches = task.getProject() != null
                && task.getProject().getName() != null
                && task.getProject().getName().toLowerCase(Locale.ROOT).contains(normalizedSearchTerm);

        return idMatches || titleMatches || projectMatches;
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

    private String safeTaskTitle(Task task) {
        if (task == null || task.getTitle() == null) {
            return "";
        }

        return task.getTitle();
    }

    /**
     * Legt die fachliche Sortierreihenfolge für Aufgabenstatus fest.
     */
    private int getTaskStatusSortValue(TaskStatus status) {
        if (status == TaskStatus.OPEN) {
            return 1;
        }

        if (status == TaskStatus.IN_PROGRESS) {
            return 2;
        }

        if (status == TaskStatus.DONE) {
            return 3;
        }

        return 99;
    }

    private boolean hasValidUser(User user) {
        return user != null && user.getId() != null && user.getRole() != null;
    }

    private boolean isInvolvedInProject(Project project, User user) {
        return project != null
                && user != null
                && (project.isProjectLead(user) || project.isEmployee(user));
    }
}