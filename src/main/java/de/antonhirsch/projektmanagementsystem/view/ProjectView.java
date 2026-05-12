package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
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
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.service.ProjectService;
import de.antonhirsch.projektmanagementsystem.service.ProjectTaskCountMode;
import de.antonhirsch.projektmanagementsystem.service.TaskService;
import de.antonhirsch.projektmanagementsystem.service.TenantService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stellt die Projektübersicht und Projektverwaltung bereit.
 *
 * <p>Die View zeigt nur Projekte, die der angemeldete Benutzer sehen darf.
 * Admins können alle Projekte verwalten, Projektleitungen können Projekte
 * anlegen und eigene Projekte verwalten. Mitarbeitende sehen ausschließlich
 * Projekte mit eigener Beteiligung.</p>
 */
@Route(value = "projects", layout = MainLayout.class)
@PageTitle("Projekte | Projektmanagementsystem")
@PermitAll
public class ProjectView extends VerticalLayout {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final String GRID_ID_COLUMN_WIDTH = "80px";
    private static final String GRID_STANDARD_COLUMN_WIDTH = "180px";
    private static final String GRID_FIXED_COLUMN_WIDTH = "170px";

    private final ProjectService projectService;
    private final TaskService taskService;
    private final UserService userService;
    private final TenantService tenantService;
    private final transient AuthenticationContext authenticationContext;

    private final Grid<Project> projectGrid = new Grid<>(Project.class, false);

    private final TextField searchField = new TextField("Suche");
    private final Button filterButton = new Button("Filter");
    private final Button resetFilterButton = new Button("Filter zurücksetzen");

    private ProjectStatus selectedStatusFilter;
    private Tenant selectedTenantFilter;
    private User selectedProjectLeadFilter;

    private Integer selectedMinimumProgress;
    private Integer selectedMaximumProgress;
    private Integer selectedMinimumTaskCount;
    private Integer selectedMaximumTaskCount;

    private final User currentUser;

    public ProjectView(
            ProjectService projectService,
            TaskService taskService,
            UserService userService,
            TenantService tenantService,
            AuthenticationContext authenticationContext
    ) {
        this.projectService = projectService;
        this.taskService = taskService;
        this.userService = userService;
        this.tenantService = tenantService;
        this.authenticationContext = authenticationContext;
        this.currentUser = loadCurrentUser();

        configureLayout();
        configureFilters();
        configureGrid();

        add(createHeader(), projectGrid);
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
        searchField.setPlaceholder("ID oder Projekt");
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
        resetFilterButton.addClickListener(event -> resetProjectFilters());
    }

    private Component createHeader() {
        H2 title = new H2("Projektverwaltung");
        title.getStyle().set("margin", "0");

        HorizontalLayout titleRow = new HorizontalLayout(title);
        titleRow.setWidthFull();
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);
        titleRow.expand(title);

        if (projectService.canCreateProject(currentUser)) {
            Button createProjectButton = new Button(
                    "Projekt anlegen",
                    event -> openProjectDialog(null)
            );
            createProjectButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            titleRow.add(createProjectButton);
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
        projectGrid.setWidthFull();
        projectGrid.setHeightFull();
        projectGrid.getStyle()
                .set("min-width", "0")
                .set("max-width", "100%");

        projectGrid.addColumn(Project::getId)
                .setHeader("ID")
                .setWidth(GRID_ID_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(safe(project.getName()))
                ))
                .setHeader("Projekt")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(project -> safe(project.getName()))
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(formatTenant(project.getTenant()))
                ))
                .setHeader("Mandant")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(project -> formatTenant(project.getTenant()))
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(formatUsers(project.getProjectLeads()))
                ))
                .setHeader("Projektleitung")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(project -> formatUsers(project.getProjectLeads()))
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(taskService.formatProjectProgress(project.getId()))
                ))
                .setHeader("Fortschritt")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(this::getProjectProgressPercentage)
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(String.valueOf(countAllProjectTasks(project)))
                ))
                .setHeader("Anzahl Aufgaben")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(this::countAllProjectTasks)
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(formatDateTime(getLatestProjectDate(project)))
                ))
                .setHeader("Letzte Änderung")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(project -> {
                    LocalDateTime latestDate = getLatestProjectDate(project);
                    return latestDate != null ? latestDate : LocalDateTime.MIN;
                })
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<Span, Project>(
                        project -> createGridTextSpan(formatProjectStatus(project.getStatus()))
                ))
                .setHeader("Status")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(project -> getProjectStatusSortValue(project.getStatus()))
                .setSortable(true);

        projectGrid.addColumn(new ComponentRenderer<>(this::createActionMenu))
                .setHeader("Aktionen")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0);

        projectGrid.addItemDoubleClickListener(event -> navigateToProjectDetails(event.getItem()));
    }

    private MenuBar createActionMenu(Project project) {
        MenuBar menuBar = new MenuBar();
        menuBar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        menuBar.setWidth("48px");

        MenuItem actionsItem = menuBar.addItem("...");
        actionsItem.getElement().setProperty("title", "Aktionen");

        actionsItem.getSubMenu().addItem(
                "Details anzeigen",
                event -> navigateToProjectDetails(project)
        );

        if (projectService.canEditBasicProjectData(project, currentUser)) {
            actionsItem.getSubMenu().addItem(
                    "Bearbeiten",
                    event -> openProjectDialog(project)
            );
        }

        if (projectService.canChangeStatus(project, currentUser)) {
            if (project.getStatus() == ProjectStatus.ACTIVE) {
                actionsItem.getSubMenu().addItem(
                        "Abgeschlossen setzen",
                        event -> openCompleteDialog(project)
                );

                actionsItem.getSubMenu().addItem(
                        "Archivieren",
                        event -> openArchiveDialog(project)
                );
            }

            if (project.getStatus() == ProjectStatus.COMPLETED) {
                actionsItem.getSubMenu().addItem(
                        "Archivieren",
                        event -> openArchiveDialog(project)
                );
            }
        }

        if (projectService.canActivateProject(project, currentUser)) {
            actionsItem.getSubMenu().addItem(
                    "Reaktivieren",
                    event -> openActivateDialog(project)
            );
        }

        if (projectService.canDeleteProject(project, currentUser)) {
            actionsItem.getSubMenu().addItem(
                    "Löschen",
                    event -> openDeleteDialog(project)
            );
        }

        return menuBar;
    }

    private void navigateToProjectDetails(Project project) {
        if (project == null || project.getId() == null) {
            showError("Das Projekt konnte nicht geöffnet werden.");
            return;
        }

        UI.getCurrent().navigate(
                ProjectDetailView.class,
                new RouteParameters("projectId", project.getId().toString())
        );
    }

    private void refreshGrid() {
        Long selectedTenantId = selectedTenantFilter != null
                ? selectedTenantFilter.getId()
                : null;

        Long selectedProjectLeadId = selectedProjectLeadFilter != null
                ? selectedProjectLeadFilter.getId()
                : null;

        List<Project> filteredProjects = projectService.findVisibleProjectsForUser(
                        currentUser,
                        searchField.getValue(),
                        selectedStatusFilter,
                        selectedTenantId,
                        selectedProjectLeadId,
                        null
                )
                .stream()
                .filter(this::matchesProgressFilter)
                .filter(this::matchesTaskCountFilter)
                .sorted(Comparator.comparing(
                        Project::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .toList();

        projectGrid.setItems(filteredProjects);
    }

    private void openFilterDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekte filtern");
        dialog.setWidth("600px");

        List<Tenant> tenantCandidates = loadTenantFilterItems();
        List<User> projectLeadCandidates = userService.findProjectLeadCandidates();

        ComboBox<Tenant> tenantFilter = new ComboBox<>("Mandant");
        tenantFilter.setItems(tenantCandidates);
        tenantFilter.setItemLabelGenerator(this::formatTenant);
        tenantFilter.setClearButtonVisible(true);
        tenantFilter.setPlaceholder("Alle");
        tenantFilter.setValue(matchTenantFromCandidates(selectedTenantFilter, tenantCandidates));

        ComboBox<User> projectLeadFilter = new ComboBox<>("Projektleitung");
        projectLeadFilter.setItems(projectLeadCandidates);
        projectLeadFilter.setItemLabelGenerator(User::getUsername);
        projectLeadFilter.setClearButtonVisible(true);
        projectLeadFilter.setPlaceholder("Alle");
        projectLeadFilter.setValue(matchUserFromCandidates(selectedProjectLeadFilter, projectLeadCandidates));

        Span progressHeading = createFilterHeading("Fortschritt");
        IntegerField minimumProgressFilter = createIntegerFilterField("Min", selectedMinimumProgress);
        IntegerField maximumProgressFilter = createIntegerFilterField("Max", selectedMaximumProgress);

        Span taskCountHeading = createFilterHeading("Anzahl Aufgaben");
        IntegerField minimumTaskCountFilter = createIntegerFilterField("Min", selectedMinimumTaskCount);
        IntegerField maximumTaskCountFilter = createIntegerFilterField("Max", selectedMaximumTaskCount);

        ComboBox<ProjectStatus> statusFilter = new ComboBox<>("Status");
        statusFilter.setItems(ProjectStatus.values());
        statusFilter.setItemLabelGenerator(this::formatProjectStatus);
        statusFilter.setClearButtonVisible(true);
        statusFilter.setPlaceholder("Alle");
        statusFilter.setValue(selectedStatusFilter);

        FormLayout formLayout = createTwoColumnFormLayout(
                tenantFilter,
                projectLeadFilter,
                progressHeading,
                minimumProgressFilter,
                maximumProgressFilter,
                taskCountHeading,
                minimumTaskCountFilter,
                maximumTaskCountFilter,
                statusFilter
        );
        formLayout.setColspan(statusFilter, 2);
        formLayout.setColspan(progressHeading, 2);
        formLayout.setColspan(taskCountHeading, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button applyButton = new Button("Anwenden", event -> {
            if (!isRangeFilterValid(minimumProgressFilter, maximumProgressFilter, "Fortschritt", 0, 100)) {
                return;
            }

            if (!isRangeFilterValid(minimumTaskCountFilter, maximumTaskCountFilter, "Anzahl Aufgaben", 0, null)) {
                return;
            }

            selectedTenantFilter = tenantFilter.getValue();
            selectedProjectLeadFilter = projectLeadFilter.getValue();
            selectedStatusFilter = statusFilter.getValue();
            selectedMinimumProgress = minimumProgressFilter.getValue();
            selectedMaximumProgress = maximumProgressFilter.getValue();
            selectedMinimumTaskCount = minimumTaskCountFilter.getValue();
            selectedMaximumTaskCount = maximumTaskCountFilter.getValue();

            dialog.close();
            refreshGrid();
        });
        applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(createDialogContent(formLayout));
        dialog.getFooter().add(cancelButton, applyButton);
        dialog.open();
    }

    private void resetProjectFilters() {
        selectedStatusFilter = null;
        selectedTenantFilter = null;
        selectedProjectLeadFilter = null;
        selectedMinimumProgress = null;
        selectedMaximumProgress = null;
        selectedMinimumTaskCount = null;
        selectedMaximumTaskCount = null;

        searchField.clear();
        refreshGrid();
    }

    /**
     * Öffnet den Dialog zum Erstellen oder Bearbeiten eines Projekts.
     *
     * <p>Admins können Projektleitungen frei verwalten. Projektleitungen werden
     * beim Anlegen automatisch selbst als Projektleitung übernommen und können
     * bestehende Projektleitungszuordnungen nicht frei verändern.</p>
     */
    private void openProjectDialog(Project project) {
        Project editedProject = project != null ? project : new Project();
        boolean isNewProject = editedProject.getId() == null;

        if (isNewProject && !projectService.canCreateProject(currentUser)) {
            showError("Nur Admins und Projektleitungen dürfen neue Projekte erstellen.");
            return;
        }

        if (!isNewProject && !projectService.canManageProject(editedProject, currentUser)) {
            showError("Sie dürfen dieses Projekt nicht bearbeiten.");
            return;
        }

        boolean canManageProject = isNewProject
                ? projectService.canCreateProject(currentUser)
                : projectService.canManageProject(editedProject, currentUser);

        List<Tenant> tenantCandidates = tenantService.findAll();
        List<User> projectLeadCandidates = loadProjectLeadCandidatesForProjectDialog(editedProject, isNewProject);
        List<User> employeeCandidates = userService.findEmployeeCandidates();

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(isNewProject ? "Neues Projekt anlegen" : "Projekt bearbeiten");

        TextField nameField = new TextField("Projekt");
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setValue(safe(editedProject.getName()));

        ComboBox<Tenant> tenantField = new ComboBox<>("Mandant");
        tenantField.setItems(tenantCandidates);
        tenantField.setItemLabelGenerator(this::formatTenant);
        tenantField.setWidthFull();
        tenantField.setRequiredIndicatorVisible(true);
        tenantField.setEnabled(canManageProject);
        tenantField.setValue(matchTenantFromCandidates(editedProject.getTenant(), tenantCandidates));

        MultiSelectComboBox<User> projectLeadsField = new MultiSelectComboBox<>("Projektleitung");
        projectLeadsField.setItems(projectLeadCandidates);
        projectLeadsField.setItemLabelGenerator(User::getUsername);
        projectLeadsField.setWidthFull();
        projectLeadsField.setRequiredIndicatorVisible(true);
        projectLeadsField.setEnabled(isAdmin());
        projectLeadsField.setValue(determineInitialProjectLeadSelection(
                editedProject,
                isNewProject,
                projectLeadCandidates
        ));

        if (!isAdmin()) {
            projectLeadsField.setHelperText(
                    "Projektleitungen können diese Zuordnung nicht frei verändern. "
                            + "Beim Anlegen wird die angemeldete Projektleitung automatisch übernommen."
            );
        }

        MultiSelectComboBox<User> employeesField = new MultiSelectComboBox<>("Mitarbeitende");
        employeesField.setItems(employeeCandidates);
        employeesField.setItemLabelGenerator(User::getUsername);
        employeesField.setWidthFull();
        employeesField.setEnabled(canManageProject);
        employeesField.setValue(matchUsersFromCandidates(editedProject.getEmployees(), employeeCandidates));

        TextArea descriptionField = new TextArea("Beschreibung");
        descriptionField.setWidthFull();
        descriptionField.setMinHeight("120px");
        descriptionField.setValue(safe(editedProject.getDescription()));

        FormLayout formLayout = createTwoColumnFormLayout(
                nameField,
                tenantField,
                projectLeadsField,
                employeesField,
                descriptionField
        );
        formLayout.setColspan(descriptionField, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button saveButton = new Button("Speichern", event -> {
            if (!isProjectFormValid(nameField, tenantField, projectLeadsField, employeesField, true, true)) {
                return;
            }

            Set<User> projectLeadsToSave = determineProjectLeadsForSave(
                    editedProject,
                    isNewProject,
                    projectLeadsField.getValue()
            );

            try {
                if (isNewProject) {
                    projectService.createProject(
                            nameField.getValue(),
                            normalizeOptionalText(descriptionField.getValue()),
                            ProjectStatus.ACTIVE,
                            tenantField.getValue(),
                            projectLeadsToSave,
                            employeesField.getValue(),
                            currentUser
                    );

                    showSuccess("Projekt wurde angelegt.");
                } else {
                    projectService.updateProject(
                            editedProject.getId(),
                            nameField.getValue(),
                            normalizeOptionalText(descriptionField.getValue()),
                            editedProject.getStatus(),
                            tenantField.getValue(),
                            projectLeadsToSave,
                            employeesField.getValue(),
                            currentUser
                    );

                    showSuccess("Projekt wurde aktualisiert.");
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

    private void openCompleteDialog(Project project) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekt abgeschlossen setzen");

        Paragraph message = new Paragraph(
                "Soll das Projekt \"" + formatProjectName(project) + "\" wirklich auf \"Abgeschlossen\" gesetzt werden? "
                        + "Alle zugehörigen Aufgaben werden dabei ebenfalls auf \"Erledigt\" gesetzt."
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button completeButton = new Button("Abgeschlossen setzen", event -> {
            try {
                projectService.completeProject(project.getId(), currentUser);
                showSuccess("Projekt wurde auf Abgeschlossen gesetzt.");
                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        completeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, completeButton);
        dialog.open();
    }

    private void openArchiveDialog(Project project) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekt archivieren");

        Paragraph message = new Paragraph(
                "Soll das Projekt \"" + formatProjectName(project) + "\" wirklich archiviert werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button archiveButton = new Button("Archivieren", event -> {
            try {
                projectService.archiveProject(project.getId(), currentUser);
                showSuccess("Projekt wurde archiviert.");
                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        archiveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, archiveButton);
        dialog.open();
    }

    private void openActivateDialog(Project project) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekt reaktivieren");

        Paragraph message = new Paragraph(
                "Soll das Projekt \"" + formatProjectName(project) + "\" wirklich wieder auf \"Aktiv\" gesetzt werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button activateButton = new Button("Reaktivieren", event -> {
            try {
                projectService.activateProject(project.getId(), currentUser);
                showSuccess("Projekt wurde reaktiviert.");
                dialog.close();
                refreshGrid();
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        activateButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, activateButton);
        dialog.open();
    }

    private void openDeleteDialog(Project project) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekt löschen");

        Paragraph message = new Paragraph(
                "Soll das Projekt \"" + formatProjectName(project) + "\" wirklich dauerhaft gelöscht werden? "
                        + "Alle zugehörigen Aufgaben werden dabei ebenfalls gelöscht."
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                projectService.deleteProject(project.getId(), currentUser);
                showSuccess("Projekt wurde gelöscht.");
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

    /**
     * Prüft die wichtigsten Eingaben des Projektformulars.
     *
     * <p>Zusätzlich wird verhindert, dass ein Benutzer im selben Projekt zugleich
     * als Projektleitung und als Mitarbeitender eingetragen wird.</p>
     */
    private boolean isProjectFormValid(
            TextField nameField,
            ComboBox<Tenant> tenantField,
            MultiSelectComboBox<User> projectLeadsField,
            MultiSelectComboBox<User> employeesField,
            boolean requiresTenant,
            boolean requiresProjectLead
    ) {
        if (nameField.getValue() == null || nameField.getValue().isBlank()) {
            showError("Bitte geben Sie ein Projekt ein.");
            return false;
        }

        if (requiresTenant && tenantField.getValue() == null) {
            showError("Bitte wählen Sie einen Mandanten aus.");
            return false;
        }

        if (requiresProjectLead
                && (projectLeadsField.getValue() == null || projectLeadsField.getValue().isEmpty())) {
            showError("Bitte wählen Sie mindestens eine Projektleitung aus.");
            return false;
        }

        if (hasOverlappingUsers(projectLeadsField.getValue(), employeesField.getValue())) {
            showError("Ein Benutzer darf in demselben Projekt nicht gleichzeitig Projektleitung und Mitarbeitender sein.");
            return false;
        }

        return true;
    }

    private boolean hasOverlappingUsers(Set<User> projectLeads, Set<User> employees) {
        if (projectLeads == null || projectLeads.isEmpty() || employees == null || employees.isEmpty()) {
            return false;
        }

        for (User projectLead : projectLeads) {
            if (projectLead == null || projectLead.getId() == null) {
                continue;
            }

            for (User employee : employees) {
                if (employee != null && Objects.equals(projectLead.getId(), employee.getId())) {
                    return true;
                }
            }
        }

        return false;
    }

    private List<User> loadProjectLeadCandidatesForProjectDialog(Project project, boolean isNewProject) {
        if (isAdmin()) {
            return userService.findProjectLeadCandidates();
        }

        if (isProjectLead()) {
            if (isNewProject) {
                return List.of(currentUser);
            }

            if (project.getProjectLeads() != null && !project.getProjectLeads().isEmpty()) {
                return project.getProjectLeads()
                        .stream()
                        .filter(Objects::nonNull)
                        .sorted(Comparator.comparing(this::safeUsername, String.CASE_INSENSITIVE_ORDER))
                        .toList();
            }

            return List.of(currentUser);
        }

        return List.of();
    }

    private Set<User> determineInitialProjectLeadSelection(
            Project project,
            boolean isNewProject,
            List<User> projectLeadCandidates
    ) {
        if (isNewProject && isProjectLead()) {
            User currentUserCandidate = matchUserFromCandidates(currentUser, projectLeadCandidates);
            return currentUserCandidate != null ? Set.of(currentUserCandidate) : Set.of(currentUser);
        }

        Set<User> selectedProjectLeads = matchUsersFromCandidates(project.getProjectLeads(), projectLeadCandidates);

        if (!selectedProjectLeads.isEmpty()) {
            return selectedProjectLeads;
        }

        if (isProjectLead()) {
            return Set.of(currentUser);
        }

        return selectedProjectLeads;
    }

    private Set<User> determineProjectLeadsForSave(
            Project project,
            boolean isNewProject,
            Set<User> selectedProjectLeads
    ) {
        if (isAdmin()) {
            return copyUsers(selectedProjectLeads);
        }

        if (isProjectLead()) {
            if (isNewProject) {
                return Set.of(currentUser);
            }

            Set<User> existingProjectLeads = copyUsers(project.getProjectLeads());
            return existingProjectLeads.isEmpty() ? Set.of(currentUser) : existingProjectLeads;
        }

        return Set.of();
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

    private List<Tenant> loadTenantFilterItems() {
        if (projectService.canManageProjects(currentUser)) {
            return tenantService.findAll();
        }

        Set<Long> seenTenantIds = new HashSet<>();

        return projectService.findVisibleProjectsForUser(currentUser, null, null, null, null, null)
                .stream()
                .map(Project::getTenant)
                .filter(tenant -> tenant != null && tenant.getId() != null)
                .filter(tenant -> seenTenantIds.add(tenant.getId()))
                .sorted(Comparator.comparing(Tenant::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private boolean isAdmin() {
        return currentUser != null && currentUser.getRole() == Role.ADMIN;
    }

    private boolean isProjectLead() {
        return currentUser != null && currentUser.getRole() == Role.PROJECT_LEAD;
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

    private User matchUserFromCandidates(User selectedUser, List<User> candidates) {
        if (selectedUser == null || selectedUser.getId() == null || candidates == null) {
            return null;
        }

        return candidates.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), selectedUser.getId()))
                .findFirst()
                .orElse(null);
    }

    private Set<User> matchUsersFromCandidates(Set<User> selectedUsers, List<User> candidates) {
        Set<User> result = new HashSet<>();

        if (selectedUsers == null || selectedUsers.isEmpty() || candidates == null || candidates.isEmpty()) {
            return result;
        }

        for (User selectedUser : selectedUsers) {
            for (User candidate : candidates) {
                if (selectedUser != null && Objects.equals(selectedUser.getId(), candidate.getId())) {
                    result.add(candidate);
                }
            }
        }

        return result;
    }

    private Set<User> copyUsers(Set<User> users) {
        if (users == null) {
            return new HashSet<>();
        }

        return new HashSet<>(users);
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

    private Span createFilterHeading(String text) {
        Span heading = new Span(text);
        heading.getStyle()
                .set("font-weight", "600")
                .set("margin-top", "var(--lumo-space-s)");

        return heading;
    }

    private IntegerField createIntegerFilterField(String label, Integer value) {
        IntegerField field = new IntegerField(label);
        field.setMin(0);
        field.setStepButtonsVisible(true);
        field.setPlaceholder("Alle");
        field.setValue(value);

        return field;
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

    private boolean isRangeFilterValid(
            IntegerField minimumField,
            IntegerField maximumField,
            String label,
            Integer allowedMinimum,
            Integer allowedMaximum
    ) {
        Integer minimumValue = minimumField.getValue();
        Integer maximumValue = maximumField.getValue();

        if (minimumValue != null && allowedMinimum != null && minimumValue < allowedMinimum) {
            showError(label + " darf nicht kleiner als " + allowedMinimum + " sein.");
            return false;
        }

        if (maximumValue != null && allowedMaximum != null && maximumValue > allowedMaximum) {
            showError(label + " darf nicht größer als " + allowedMaximum + " sein.");
            return false;
        }

        if (minimumValue != null && maximumValue != null && minimumValue > maximumValue) {
            showError("Der minimale Wert für " + label + " darf nicht größer als der maximale Wert sein.");
            return false;
        }

        return true;
    }

    private boolean matchesProgressFilter(Project project) {
        double progress = getProjectProgressPercentage(project);

        if (selectedMinimumProgress != null && progress < selectedMinimumProgress) {
            return false;
        }

        return selectedMaximumProgress == null || progress <= selectedMaximumProgress;
    }

    private boolean matchesTaskCountFilter(Project project) {
        long taskCount = countAllProjectTasks(project);

        if (selectedMinimumTaskCount != null && taskCount < selectedMinimumTaskCount) {
            return false;
        }

        return selectedMaximumTaskCount == null || taskCount <= selectedMaximumTaskCount;
    }

    private double getProjectProgressPercentage(Project project) {
        if (project == null || project.getId() == null) {
            return 0;
        }

        return taskService.calculateProgressPercentage(project.getId());
    }

    private Long countAllProjectTasks(Project project) {
        if (project == null || project.getId() == null) {
            return 0L;
        }

        return taskService.countProjectTasks(project.getId(), ProjectTaskCountMode.TOTAL);
    }

    private LocalDateTime getLatestProjectDate(Project project) {
        if (project == null) {
            return null;
        }

        LocalDateTime latestDate = project.getCreatedAt();

        if (project.getUpdatedAt() != null
                && (latestDate == null || project.getUpdatedAt().isAfter(latestDate))) {
            latestDate = project.getUpdatedAt();
        }

        if (project.getCompletedAt() != null
                && (latestDate == null || project.getCompletedAt().isAfter(latestDate))) {
            latestDate = project.getCompletedAt();
        }

        return latestDate;
    }

    private int getProjectStatusSortValue(ProjectStatus status) {
        if (status == ProjectStatus.ACTIVE) {
            return 1;
        }

        if (status == ProjectStatus.COMPLETED) {
            return 2;
        }

        if (status == ProjectStatus.ARCHIVED) {
            return 3;
        }

        return 99;
    }

    private String formatProjectName(Project project) {
        if (project == null) {
            return "-";
        }

        if (project.getName() == null || project.getName().isBlank()) {
            return "Projekt " + formatValue(project.getId());
        }

        return project.getName();
    }

    private String formatTenant(Tenant tenant) {
        if (tenant == null || tenant.getName() == null || tenant.getName().isBlank()) {
            return "-";
        }

        return tenant.getName();
    }

    private String formatProjectStatus(ProjectStatus status) {
        if (status == null) {
            return "-";
        }

        return status.getDisplayName();
    }

    private String formatUsers(Set<User> users) {
        if (users == null || users.isEmpty()) {
            return "-";
        }

        String formattedUsers = users.stream()
                .filter(Objects::nonNull)
                .map(this::safeUsername)
                .filter(username -> !username.isBlank())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));

        return formattedUsers.isBlank() ? "-" : formattedUsers;
    }

    private String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            return "-";
        }

        return dateTime.format(DATE_TIME_FORMATTER);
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

    private String safeUsername(User user) {
        if (user == null || user.getUsername() == null) {
            return "";
        }

        return user.getUsername();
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
