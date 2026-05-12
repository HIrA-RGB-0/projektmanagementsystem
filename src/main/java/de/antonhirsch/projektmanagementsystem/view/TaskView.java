package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.contextmenu.MenuItem;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.menubar.MenuBar;
import com.vaadin.flow.component.menubar.MenuBarVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.service.ProjectService;
import de.antonhirsch.projektmanagementsystem.service.TaskService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Stellt die zentrale Übersicht zur Verwaltung von Aufgaben bereit.
 *
 * <p>Sichtbarkeit und Bearbeitungsrechte ergeben sich aus dem zugehörigen
 * Projekt und werden über die Service-Schicht geprüft.</p>
 */
@Route(value = "tasks", layout = MainLayout.class)
@PageTitle("Aufgaben | Projektmanagementsystem")
@PermitAll
public class TaskView extends VerticalLayout {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final String GRID_ID_COLUMN_WIDTH = "80px";
    private static final String GRID_STANDARD_COLUMN_WIDTH = "180px";
    private static final String GRID_FIXED_COLUMN_WIDTH = "170px";

    private final TaskService taskService;
    private final ProjectService projectService;
    private final UserService userService;
    private final transient AuthenticationContext authenticationContext;

    private final Grid<Task> taskGrid = new Grid<>(Task.class, false);

    private final TextField searchField = new TextField("Suche");
    private final Button filterButton = new Button("Filter");
    private final Button resetFilterButton = new Button("Filter zurücksetzen");

    private Tenant selectedTenantFilter;
    private Project selectedProjectFilter;
    private TaskStatus selectedStatusFilter;

    private final User currentUser;

    public TaskView(
            TaskService taskService,
            ProjectService projectService,
            UserService userService,
            AuthenticationContext authenticationContext
    ) {
        this.taskService = taskService;
        this.projectService = projectService;
        this.userService = userService;
        this.authenticationContext = authenticationContext;
        this.currentUser = loadCurrentUser();

        configureLayout();
        configureFilters();
        configureGrid();

        add(createHeader(), taskGrid);
        refreshGrid();
    }

    private void configureLayout() {
        setSizeFull();
        setPadding(true);
        setSpacing(true);

        getStyle()
                .set("min-width", "0")
                .set("overflow-x", "hidden");
    }

    private void configureFilters() {
        configureSearchField();
        configureFilterButton();
        configureResetFilterButton();
    }

    private void configureSearchField() {
        searchField.setPlaceholder("ID oder Aufgabe");
        searchField.setClearButtonVisible(true);
        searchField.setValueChangeMode(ValueChangeMode.LAZY);
        searchField.setWidth("260px");
        searchField.addValueChangeListener(event -> refreshGrid());
    }

    private void configureFilterButton() {
        filterButton.addClickListener(event -> openFilterDialog());
    }

    private void configureResetFilterButton() {
        resetFilterButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        resetFilterButton.addClickListener(event -> resetTaskFilters());
    }

    private Component createHeader() {
        H2 title = new H2("Aufgabenverwaltung");
        title.getStyle().set("margin", "0");

        HorizontalLayout titleRow = new HorizontalLayout(title);
        titleRow.setWidthFull();
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);
        titleRow.expand(title);

        if (!loadManageableProjectCandidates().isEmpty()) {
            Button createTaskButton = new Button(
                    "Aufgabe anlegen",
                    event -> openTaskDialog(null)
            );
            createTaskButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            titleRow.add(createTaskButton);
        }

        HorizontalLayout searchAndFilterRow = new HorizontalLayout(
                searchField,
                filterButton,
                resetFilterButton
        );
        searchAndFilterRow.setWidthFull();
        searchAndFilterRow.setAlignItems(FlexComponent.Alignment.END);
        searchAndFilterRow.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-s)");

        VerticalLayout header = new VerticalLayout(titleRow, searchAndFilterRow);
        header.setWidthFull();
        header.setPadding(false);
        header.setSpacing(true);

        return header;
    }

    private void configureGrid() {
        taskGrid.setWidthFull();
        taskGrid.setHeightFull();
        taskGrid.getStyle()
                .set("min-width", "0")
                .set("max-width", "100%");

        taskGrid.addColumn(Task::getId)
                .setHeader("ID")
                .setWidth(GRID_ID_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<Span, Task>(
                        task -> createGridTextSpan(safe(task.getTitle()))
                ))
                .setHeader("Aufgabe")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(task -> safe(task.getTitle()))
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<Span, Task>(
                        task -> createGridTextSpan(formatProject(task.getProject()))
                ))
                .setHeader("Projekt")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(task -> formatProject(task.getProject()))
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<Span, Task>(
                        task -> createGridTextSpan(formatTenant(getTaskTenant(task)))
                ))
                .setHeader("Mandant")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(task -> formatTenant(getTaskTenant(task)))
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<Span, Task>(
                        task -> createGridTextSpan(formatDateTime(getLatestTaskDate(task)))
                ))
                .setHeader("Letzte Änderung")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(task -> {
                    LocalDateTime latestDate = getLatestTaskDate(task);
                    return latestDate != null ? latestDate : LocalDateTime.MIN;
                })
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<Span, Task>(
                        task -> createGridTextSpan(formatTaskStatus(task.getStatus()))
                ))
                .setHeader("Status")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(task -> getTaskStatusSortValue(task.getStatus()))
                .setSortable(true);

        taskGrid.addColumn(new ComponentRenderer<>(this::createActionMenu))
                .setHeader("Aktionen")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0);

        taskGrid.addItemDoubleClickListener(event -> navigateToTaskDetails(event.getItem()));
    }

    private void refreshGrid() {
        Long tenantId = selectedTenantFilter != null
                ? selectedTenantFilter.getId()
                : null;

        Long projectId = selectedProjectFilter != null
                ? selectedProjectFilter.getId()
                : null;

        List<Task> visibleTasks = taskService.findVisibleTasksForUser(
                        currentUser,
                        searchField.getValue(),
                        tenantId,
                        projectId,
                        selectedStatusFilter
                )
                .stream()
                .sorted(Comparator.comparing(
                        Task::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .toList();

        taskGrid.setItems(visibleTasks);
    }

    private MenuBar createActionMenu(Task task) {
        MenuBar menuBar = new MenuBar();
        menuBar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        menuBar.setWidth("48px");

        MenuItem actionsItem = menuBar.addItem("...");
        actionsItem.getElement().setProperty("title", "Aktionen");

        actionsItem.getSubMenu().addItem(
                "Details anzeigen",
                event -> navigateToTaskDetails(task)
        );

        if (!taskService.canManageTask(task, currentUser)) {
            return menuBar;
        }

        actionsItem.getSubMenu().addItem(
                "Bearbeiten",
                event -> openTaskDialog(task)
        );

        MenuItem statusItem = actionsItem.getSubMenu().addItem("Status ändern");

        for (TaskStatus status : TaskStatus.values()) {
            if (task.getStatus() == status) {
                continue;
            }

            statusItem.getSubMenu().addItem(
                    formatTaskStatus(status) + " setzen",
                    event -> openStatusChangeDialog(
                            task,
                            status,
                            "Aufgabenstatus ändern",
                            "Status ändern",
                            "Aufgabenstatus wurde geändert."
                    )
            );
        }

        actionsItem.getSubMenu().addItem(
                "Löschen",
                event -> openDeleteDialog(task)
        );

        return menuBar;
    }

    private void navigateToTaskDetails(Task task) {
        if (task == null || task.getId() == null) {
            showError("Die Aufgabe konnte nicht geöffnet werden.");
            return;
        }

        UI.getCurrent().navigate(
                TaskDetailView.class,
                new RouteParameters("taskId", task.getId().toString())
        );
    }

    private void openFilterDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Aufgaben filtern");
        dialog.setWidth("520px");

        List<Tenant> tenantCandidates = loadVisibleTenantCandidates();

        ComboBox<Tenant> tenantField = new ComboBox<>("Mandant");
        tenantField.setClearButtonVisible(true);
        tenantField.setPlaceholder("Alle");
        tenantField.setWidthFull();
        tenantField.setItems(tenantCandidates);
        tenantField.setItemLabelGenerator(this::formatTenant);
        tenantField.setValue(matchTenantFromCandidates(selectedTenantFilter, tenantCandidates));

        ComboBox<Project> projectField = new ComboBox<>("Projekt");
        projectField.setClearButtonVisible(true);
        projectField.setPlaceholder("Alle");
        projectField.setWidthFull();
        projectField.setItemLabelGenerator(this::formatProjectWithTenant);

        List<Project> initialProjectCandidates =
                filterProjectsByTenant(loadVisibleProjectCandidates(), tenantField.getValue());
        projectField.setItems(initialProjectCandidates);
        projectField.setValue(matchProjectFromCandidates(selectedProjectFilter, initialProjectCandidates));

        tenantField.addValueChangeListener(event -> {
            List<Project> projectCandidates =
                    filterProjectsByTenant(loadVisibleProjectCandidates(), event.getValue());

            projectField.setItems(projectCandidates);

            if (!containsProject(projectCandidates, projectField.getValue())) {
                projectField.clear();
            }
        });

        ComboBox<TaskStatus> statusField = new ComboBox<>("Status");
        statusField.setClearButtonVisible(true);
        statusField.setPlaceholder("Alle");
        statusField.setWidthFull();
        statusField.setItems(TaskStatus.values());
        statusField.setItemLabelGenerator(this::formatTaskStatus);
        statusField.setValue(selectedStatusFilter);

        FormLayout formLayout = createTwoColumnFormLayout(
                projectField,
                tenantField,
                statusField
        );
        formLayout.setColspan(statusField, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button applyButton = new Button("Anwenden", event -> {
            selectedProjectFilter = projectField.getValue();
            selectedTenantFilter = tenantField.getValue();
            selectedStatusFilter = statusField.getValue();

            dialog.close();
            refreshGrid();
        });
        applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(createDialogContent(formLayout));
        dialog.getFooter().add(cancelButton, applyButton);
        dialog.open();
    }

    private void resetTaskFilters() {
        selectedTenantFilter = null;
        selectedProjectFilter = null;
        selectedStatusFilter = null;

        searchField.clear();
        refreshGrid();
    }

    /**
     * Öffnet den Dialog zum Erstellen oder Bearbeiten einer Aufgabe.
     *
     * <p>Die auswählbaren Projekte richten sich nach den Berechtigungen des
     * angemeldeten Benutzers. Mitarbeitende können die Projektzuordnung
     * bestehender Aufgaben nicht frei verändern.</p>
     */
    private void openTaskDialog(Task task) {
        boolean isNewTask = task == null || task.getId() == null;

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(isNewTask ? "Aufgabe anlegen" : "Aufgabe bearbeiten");

        TextField titleField = new TextField("Aufgabe");
        titleField.setWidthFull();
        titleField.setRequiredIndicatorVisible(true);
        titleField.setValue(task != null ? safe(task.getTitle()) : "");

        ComboBox<Project> projectField = new ComboBox<>("Projekt");
        projectField.setWidthFull();
        projectField.setRequiredIndicatorVisible(true);
        projectField.setItemLabelGenerator(this::formatProjectWithTenant);

        List<Project> projectCandidates = new ArrayList<>(loadManageableProjectCandidates());

        if (task != null && task.getProject() != null && !containsProject(projectCandidates, task.getProject())) {
            projectCandidates.add(task.getProject());
        }

        projectCandidates.sort(Comparator.comparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER));
        projectField.setItems(projectCandidates);

        if (task != null) {
            projectField.setValue(matchProjectFromCandidates(task.getProject(), projectCandidates));
        }

        boolean canChangeProject = isNewTask || taskService.canChangeTaskProject(task, currentUser);
        projectField.setEnabled(canChangeProject);

        if (!canChangeProject) {
            projectField.setHelperText("Mitarbeitende können die Projektzuordnung bestehender Aufgaben nicht ändern.");
        }

        TextArea descriptionField = new TextArea("Beschreibung");
        descriptionField.setWidthFull();
        descriptionField.setMinHeight("120px");
        descriptionField.setValue(task != null ? safe(task.getDescription()) : "");

        FormLayout formLayout = createTwoColumnFormLayout(
                titleField,
                projectField,
                descriptionField
        );
        formLayout.setColspan(descriptionField, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button saveButton = new Button("Speichern", event -> {
            if (!isTaskFormValid(titleField, projectField)) {
                return;
            }

            try {
                Project projectToSave = canChangeProject
                        ? projectField.getValue()
                        : task.getProject();

                if (isNewTask) {
                    taskService.createTask(
                            titleField.getValue(),
                            normalizeOptionalText(descriptionField.getValue()),
                            null,
                            projectToSave,
                            currentUser
                    );

                    showSuccess("Aufgabe wurde angelegt.");
                } else {
                    taskService.updateTask(
                            task.getId(),
                            titleField.getValue(),
                            normalizeOptionalText(descriptionField.getValue()),
                            null,
                            projectToSave,
                            currentUser
                    );

                    showSuccess("Aufgabe wurde aktualisiert.");
                }

                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(createDialogFormContent(formLayout));
        dialog.getFooter().add(cancelButton, saveButton);
        dialog.open();
    }

    /**
     * Prüft die wichtigsten Eingaben des Aufgabenformulars.
     */
    private boolean isTaskFormValid(TextField titleField, ComboBox<Project> projectField) {
        if (titleField.getValue() == null || titleField.getValue().isBlank()) {
            showError("Bitte geben Sie eine Aufgabe ein.");
            return false;
        }

        if (projectField.getValue() == null) {
            showError("Bitte wählen Sie ein Projekt aus.");
            return false;
        }

        return true;
    }

    /**
     * Öffnet den Dialog zum Ändern des Aufgabenstatus.
     */
    private void openStatusChangeDialog(
            Task task,
            TaskStatus targetStatus,
            String dialogTitle,
            String buttonText,
            String successMessage
    ) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(dialogTitle);

        Paragraph message = new Paragraph(
                "Soll die Aufgabe \"" + formatTaskTitle(task) + "\" wirklich auf \""
                        + formatTaskStatus(targetStatus) + "\" gesetzt werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button statusButton = new Button(buttonText, event -> {
            try {
                taskService.updateStatus(task.getId(), targetStatus, currentUser);
                showSuccess(successMessage);
                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        statusButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, statusButton);
        dialog.open();
    }

    /**
     * Öffnet den Bestätigungsdialog zum Löschen einer Aufgabe.
     */
    private void openDeleteDialog(Task task) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Aufgabe löschen");

        Paragraph message = new Paragraph(
                "Soll die Aufgabe \"" + formatTaskTitle(task) + "\" wirklich gelöscht werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                taskService.deleteTask(task.getId(), currentUser);
                showSuccess("Aufgabe wurde gelöscht.");
                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        deleteButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, deleteButton);
        dialog.open();
    }

    private List<Project> loadVisibleProjectCandidates() {
        return projectService.findVisibleProjectsForUser(currentUser, null, null, null, null, null)
                .stream()
                .sorted(Comparator.comparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<Project> loadManageableProjectCandidates() {
        return loadVisibleProjectCandidates()
                .stream()
                .filter(project -> taskService.canManageTasksInProject(project, currentUser))
                .sorted(Comparator.comparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<Tenant> loadVisibleTenantCandidates() {
        Set<Long> seenTenantIds = new HashSet<>();

        return loadVisibleProjectCandidates()
                .stream()
                .map(Project::getTenant)
                .filter(tenant -> tenant != null && tenant.getId() != null)
                .filter(tenant -> seenTenantIds.add(tenant.getId()))
                .sorted(Comparator.comparing(this::safeTenantName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private User loadCurrentUser() {
        UserDetails userDetails = authenticationContext
                .getAuthenticatedUser(UserDetails.class)
                .orElseThrow(() -> new IllegalStateException("Es ist kein Benutzer angemeldet."));

        return userService.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException(
                        "Der angemeldete Benutzer wurde nicht in der Datenbank gefunden."
                ));
    }

    private List<Project> filterProjectsByTenant(List<Project> projects, Tenant tenant) {
        if (projects == null || projects.isEmpty()) {
            return List.of();
        }

        if (tenant == null || tenant.getId() == null) {
            return projects;
        }

        return projects.stream()
                .filter(project -> project.getTenant() != null
                        && Objects.equals(project.getTenant().getId(), tenant.getId()))
                .toList();
    }

    private boolean containsProject(List<Project> projects, Project selectedProject) {
        if (projects == null || selectedProject == null || selectedProject.getId() == null) {
            return false;
        }

        return projects.stream()
                .anyMatch(project -> Objects.equals(project.getId(), selectedProject.getId()));
    }

    private Project matchProjectFromCandidates(Project selectedProject, List<Project> candidates) {
        if (selectedProject == null || selectedProject.getId() == null || candidates == null) {
            return null;
        }

        return candidates.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), selectedProject.getId()))
                .findFirst()
                .orElse(null);
    }

    private Tenant matchTenantFromCandidates(Tenant selectedTenant, List<Tenant> candidates) {
        if (selectedTenant == null || selectedTenant.getId() == null || candidates == null) {
            return null;
        }

        return candidates.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), selectedTenant.getId()))
                .findFirst()
                .orElse(null);
    }

    private Tenant getTaskTenant(Task task) {
        if (task == null || task.getProject() == null) {
            return null;
        }

        return task.getProject().getTenant();
    }

    private LocalDateTime getLatestTaskDate(Task task) {
        if (task == null) {
            return null;
        }

        LocalDateTime latestDate = task.getCreatedAt();

        if (task.getUpdatedAt() != null
                && (latestDate == null || task.getUpdatedAt().isAfter(latestDate))) {
            latestDate = task.getUpdatedAt();
        }

        if (task.getCompletedAt() != null
                && (latestDate == null || task.getCompletedAt().isAfter(latestDate))) {
            latestDate = task.getCompletedAt();
        }

        return latestDate;
    }

    private Span createGridTextSpan(String value) {
        String displayValue = value == null || value.isBlank() ? "-" : value;

        Span span = new Span(displayValue);
        span.getElement().setProperty("title", displayValue);
        span.getStyle()
                .set("display", "block")
                .set("width", "100%")
                .set("max-width", "100%")
                .set("overflow", "hidden")
                .set("text-overflow", "ellipsis")
                .set("white-space", "nowrap");

        return span;
    }

    private Paragraph createRequiredFieldsNote() {
        Paragraph note = new Paragraph("Mit * gekennzeichnete Felder sind Pflichtfelder.");
        note.getStyle()
                .set("margin", "0")
                .set("font-size", "var(--lumo-font-size-s)")
                .set("color", "var(--lumo-secondary-text-color)");

        return note;
    }

    private FormLayout createTwoColumnFormLayout(Component... components) {
        FormLayout formLayout = new FormLayout(components);
        formLayout.setWidthFull();
        formLayout.setResponsiveSteps(
                new FormLayout.ResponsiveStep("0", 1),
                new FormLayout.ResponsiveStep("600px", 2)
        );

        return formLayout;
    }

    private VerticalLayout createDialogFormContent(FormLayout formLayout) {
        VerticalLayout content = new VerticalLayout(createRequiredFieldsNote(), formLayout);
        content.setPadding(false);
        content.setSpacing(true);
        content.setWidth("min(700px, 90vw)");

        return content;
    }

    private VerticalLayout createDialogContent(Component... components) {
        VerticalLayout content = new VerticalLayout(components);
        content.setPadding(false);
        content.setSpacing(true);
        content.setWidth("min(700px, 90vw)");

        return content;
    }

    private String formatTaskTitle(Task task) {
        if (task == null) {
            return "-";
        }

        if (task.getTitle() == null || task.getTitle().isBlank()) {
            return "Aufgabe " + formatValue(task.getId());
        }

        return task.getTitle();
    }

    private String formatProject(Project project) {
        if (project == null || project.getName() == null || project.getName().isBlank()) {
            return "-";
        }

        return project.getName();
    }

    private String formatProjectWithTenant(Project project) {
        String projectName = formatProject(project);

        if (project == null || project.getTenant() == null) {
            return projectName;
        }

        String tenantName = formatTenant(project.getTenant());

        if ("-".equals(tenantName)) {
            return projectName;
        }

        return projectName + " (" + tenantName + ")";
    }

    private String formatTenant(Tenant tenant) {
        if (tenant == null || tenant.getName() == null || tenant.getName().isBlank()) {
            return "-";
        }

        return tenant.getName();
    }

    private String formatTaskStatus(TaskStatus status) {
        if (status == null) {
            return "-";
        }

        return status.getDisplayName();
    }

    private String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            return "-";
        }

        return DATE_TIME_FORMATTER.format(dateTime);
    }

    private String formatValue(Object value) {
        return value != null ? value.toString() : "-";
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private String safe(String value) {
        return value != null ? value : "";
    }

    private String safeProjectName(Project project) {
        if (project == null || project.getName() == null) {
            return "";
        }

        return project.getName();
    }

    private String safeTenantName(Tenant tenant) {
        if (tenant == null || tenant.getName() == null) {
            return "";
        }

        return tenant.getName();
    }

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

    private void showSuccess(String message) {
        Notification notification = Notification.show(message, 3000, Notification.Position.MIDDLE);
        notification.addThemeVariants(NotificationVariant.LUMO_SUCCESS);
    }

    private void showError(String message) {
        String displayMessage = message == null || message.isBlank()
                ? "Die Aktion konnte nicht ausgeführt werden."
                : message;

        Notification notification = Notification.show(displayMessage, 5000, Notification.Position.MIDDLE);
        notification.addThemeVariants(NotificationVariant.LUMO_ERROR);
    }
}
