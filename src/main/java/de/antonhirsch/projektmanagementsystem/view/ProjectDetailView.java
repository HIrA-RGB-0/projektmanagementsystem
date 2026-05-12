package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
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
 * Stellt die Detailansicht eines einzelnen Projekts bereit.
 *
 * <p>Die View lädt das Projekt anhand der Projekt-ID aus der Route und zeigt es
 * nur an, wenn der angemeldete Benutzer es fachlich sehen darf. Zusätzlich
 * werden berechtigungsabhängige Projektaktionen, Projektkennzahlen, Aufgaben,
 * beteiligte Benutzer und die Projektbeschreibung dargestellt.</p>
 */
@Route(value = "projects/:projectId", layout = MainLayout.class)
@PageTitle("Projektdetails | Projektmanagementsystem")
@PermitAll
public class ProjectDetailView extends VerticalLayout implements BeforeEnterObserver {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final ProjectService projectService;
    private final TaskService taskService;
    private final UserService userService;
    private final TenantService tenantService;
    private final transient AuthenticationContext authenticationContext;

    private final User currentUser;

    public ProjectDetailView(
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
    }

    /**
     * Lädt das angeforderte Projekt aus der Route und schützt direkte URL-Aufrufe.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String projectIdParameter = event.getRouteParameters()
                .get("projectId")
                .orElse(null);

        Long projectId = parseProjectId(projectIdParameter);

        if (projectId == null) {
            Notification.show("Die Projekt-ID ist ungültig.");
            event.rerouteTo(ProjectView.class);
            return;
        }

        Project project = projectService.findVisibleProjectById(projectId, currentUser)
                .orElse(null);

        if (project == null) {
            Notification.show("Das Projekt wurde nicht gefunden oder darf nicht angezeigt werden.");
            event.rerouteTo(ProjectView.class);
            return;
        }

        showProjectDetails(project);
    }

    private void configureLayout() {
        setWidthFull();
        setMinHeight("100%");
        setPadding(true);
        setSpacing(false);

        getStyle()
                .set("min-width", "0")
                .set("overflow-x", "hidden");
    }

    private void showProjectDetails(Project project) {
        removeAll();

        VerticalLayout content = new VerticalLayout(
                createHeader(project),
                createProjectDataSection(project),
                createProjectProgressSection(project),
                createParticipantsSection(project),
                createDescriptionSection(project)
        );

        content.setWidthFull();
        content.setMaxWidth("1100px");
        content.setPadding(false);
        content.setSpacing(true);

        content.getStyle()
                .set("margin", "0 auto")
                .set("box-sizing", "border-box")
                .set("min-width", "0");

        add(content);
    }

    private Component createHeader(Project project) {
        H2 title = new H2(formatValue(project.getName()));
        title.getStyle()
                .set("margin", "0")
                .set("line-height", "1.25");

        applyWrappingTextStyle(title);

        Button backButton = new Button(
                "Zurück zur Übersicht",
                event -> UI.getCurrent().navigate(ProjectView.class)
        );
        backButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        HorizontalLayout titleRow = new HorizontalLayout(title, backButton);
        titleRow.setWidthFull();
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);
        titleRow.expand(title);

        titleRow.getStyle()
                .set("min-width", "0")
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-m)");

        VerticalLayout header = new VerticalLayout(titleRow, createActionRow(project));
        header.setWidthFull();
        header.setPadding(false);
        header.setSpacing(true);

        return header;
    }

    private HorizontalLayout createActionRow(Project project) {
        HorizontalLayout actionRow = new HorizontalLayout();
        actionRow.setWidthFull();
        actionRow.setAlignItems(FlexComponent.Alignment.CENTER);

        actionRow.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-s)")
                .set("min-width", "0");

        if (projectService.canEditBasicProjectData(project, currentUser)) {
            Button editButton = new Button(
                    "Bearbeiten",
                    event -> openProjectDialog(project)
            );
            editButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            actionRow.add(editButton);
        }

        if (projectService.canChangeStatus(project, currentUser)) {
            if (project.getStatus() == ProjectStatus.ACTIVE) {
                Button completeButton = new Button(
                        "Abgeschlossen setzen",
                        event -> openCompleteDialog(project)
                );
                completeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                actionRow.add(completeButton);

                Button archiveButton = new Button(
                        "Archivieren",
                        event -> openArchiveDialog(project)
                );
                archiveButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
                actionRow.add(archiveButton);
            }

            if (project.getStatus() == ProjectStatus.COMPLETED) {
                Button archiveButton = new Button(
                        "Archivieren",
                        event -> openArchiveDialog(project)
                );
                archiveButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
                actionRow.add(archiveButton);
            }
        }

        if (projectService.canActivateProject(project, currentUser)) {
            Button activateButton = new Button(
                    "Reaktivieren",
                    event -> openActivateDialog(project)
            );
            activateButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            actionRow.add(activateButton);
        }

        if (projectService.canDeleteProject(project, currentUser)) {
            Button deleteButton = new Button(
                    "Löschen",
                    event -> openDeleteDialog(project)
            );
            deleteButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            actionRow.add(deleteButton);
        }

        return actionRow;
    }

    private VerticalLayout createProjectDataSection(Project project) {
        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Projekt-ID", formatValue(project.getId())),
                createInfoBlock("Projekt", formatValue(project.getName())),
                createInfoBlock("Mandant", formatTenant(project.getTenant())),
                createInfoBlock("Status", formatProjectStatus(project.getStatus()))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Erstellt am", formatDateTime(project.getCreatedAt())),
                createInfoBlock("Zuletzt bearbeitet am", formatDateTime(project.getUpdatedAt())),
                createInfoBlock("Abgeschlossen am", formatDateTime(project.getCompletedAt()))
        );

        return createSection("Projektdaten", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createProjectProgressSection(Project project) {
        Long projectId = project != null ? project.getId() : null;

        long totalTasks = taskService.countProjectTasks(projectId, ProjectTaskCountMode.TOTAL);
        long inProgressTasks = taskService.countProjectTasks(projectId, ProjectTaskCountMode.IN_PROGRESS);
        long completedTasks = taskService.countProjectTasks(projectId, ProjectTaskCountMode.DONE);
        long openTasks = totalTasks - inProgressTasks - completedTasks;

        List<Task> projectTasks = projectId != null
                ? taskService.findVisibleTasksForProject(projectId, currentUser)
                : List.of();

        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Fortschritt", taskService.formatProjectProgress(projectId)),
                createInfoBlock("Aufgaben gesamt", formatTaskCount(totalTasks))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Aufgaben offen", formatTaskCount(openTasks)),
                createInfoBlock("Aufgaben in Bearbeitung", formatTaskCount(inProgressTasks)),
                createInfoBlock("Aufgaben abgeschlossen", formatTaskCount(completedTasks))
        );

        return createSection(
                "Projektfortschritt",
                createTwoColumnLayout(leftColumn, rightColumn),
                createProjectTasksTable(projectTasks)
        );
    }

    private Component createProjectTasksTable(List<Task> projectTasks) {
        VerticalLayout table = new VerticalLayout();
        table.setPadding(false);
        table.setSpacing(false);
        table.setWidthFull();

        table.getStyle()
                .set("border", "1px solid var(--lumo-contrast-10pct)")
                .set("border-radius", "var(--lumo-border-radius-m)")
                .set("overflow", "hidden")
                .set("box-sizing", "border-box")
                .set("min-width", "0");

        table.add(createProjectTaskTableRow("Aufgabe", "Status", true));

        if (projectTasks == null || projectTasks.isEmpty()) {
            table.add(createProjectTaskTableRow("Keine Aufgaben vorhanden", "-", false));
            return table;
        }

        for (Task task : projectTasks) {
            table.add(createProjectTaskTableRow(
                    formatTaskTitle(task),
                    formatTaskStatus(task.getStatus()),
                    false
            ));
        }

        return table;
    }

    private HorizontalLayout createProjectTaskTableRow(
            String taskTitle,
            String taskStatus,
            boolean header
    ) {
        Span titleSpan = new Span(taskTitle);
        Span statusSpan = new Span(taskStatus);

        applyWrappingTextStyle(titleSpan);
        applyWrappingTextStyle(statusSpan);

        titleSpan.getStyle()
                .set("flex", "1 1 50%")
                .set("min-width", "0");

        statusSpan.getStyle()
                .set("flex", "1 1 50%")
                .set("min-width", "0");

        if (header) {
            titleSpan.getStyle()
                    .set("font-size", "var(--lumo-font-size-s)")
                    .set("font-weight", "600")
                    .set("color", "var(--lumo-secondary-text-color)");

            statusSpan.getStyle()
                    .set("font-size", "var(--lumo-font-size-s)")
                    .set("font-weight", "600")
                    .set("color", "var(--lumo-secondary-text-color)");
        }

        HorizontalLayout row = new HorizontalLayout(titleSpan, statusSpan);
        row.setWidthFull();
        row.setPadding(false);
        row.setSpacing(false);
        row.setAlignItems(FlexComponent.Alignment.CENTER);

        row.getStyle()
                .set("padding", "var(--lumo-space-s) var(--lumo-space-m)")
                .set("box-sizing", "border-box")
                .set("min-width", "0")
                .set("border-bottom", header
                        ? "1px solid var(--lumo-contrast-10pct)"
                        : "1px solid var(--lumo-contrast-5pct)");

        return row;
    }

    private VerticalLayout createParticipantsSection(Project project) {
        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Projektleitung", formatUsers(project.getProjectLeads()))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Mitarbeitende", formatUsers(project.getEmployees()))
        );

        return createSection("Beteiligte Benutzer", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createDescriptionSection(Project project) {
        Paragraph description = new Paragraph(formatDescription(project.getDescription()));

        applyWrappingTextStyle(description);

        description.getStyle()
                .set("white-space", "pre-wrap")
                .set("margin", "0")
                .set("max-width", "100%");

        return createSection("Beschreibung", description);
    }

    private HorizontalLayout createTwoColumnLayout(Component leftColumn, Component rightColumn) {
        HorizontalLayout layout = new HorizontalLayout(leftColumn, rightColumn);
        layout.setWidthFull();
        layout.setPadding(false);
        layout.setSpacing(true);

        layout.getStyle()
                .set("min-width", "0")
                .set("flex-wrap", "wrap")
                .set("align-items", "stretch")
                .set("gap", "var(--lumo-space-l)");

        leftColumn.getElement().getStyle()
                .set("flex", "1 1 320px")
                .set("min-width", "0");

        rightColumn.getElement().getStyle()
                .set("flex", "1 1 320px")
                .set("min-width", "0");

        return layout;
    }

    private VerticalLayout createInfoColumn(Component... components) {
        VerticalLayout column = new VerticalLayout(components);
        column.setPadding(false);
        column.setSpacing(true);

        column.getStyle()
                .set("min-width", "0")
                .set("box-sizing", "border-box");

        return column;
    }

    private VerticalLayout createInfoBlock(String label, String value) {
        Span labelSpan = new Span(label);
        labelSpan.getStyle()
                .set("font-size", "var(--lumo-font-size-s)")
                .set("color", "var(--lumo-secondary-text-color)");

        Span valueSpan = new Span(value == null || value.isBlank() ? "-" : value);
        valueSpan.getStyle()
                .set("font-weight", "600");

        applyWrappingTextStyle(valueSpan);

        VerticalLayout block = new VerticalLayout(labelSpan, valueSpan);
        block.setWidthFull();
        block.setPadding(false);
        block.setSpacing(false);

        block.getStyle()
                .set("min-width", "0")
                .set("box-sizing", "border-box");

        return block;
    }

    private VerticalLayout createSection(String title, Component... components) {
        H3 sectionTitle = new H3(title);
        sectionTitle.getStyle()
                .set("margin-top", "0")
                .set("margin-bottom", "var(--lumo-space-s)");

        VerticalLayout section = new VerticalLayout();
        section.add(sectionTitle);
        section.add(components);

        section.setWidthFull();
        section.setPadding(true);
        section.setSpacing(true);

        section.getStyle()
                .set("box-sizing", "border-box")
                .set("min-width", "0")
                .set("border", "1px solid var(--lumo-contrast-10pct)")
                .set("border-radius", "var(--lumo-border-radius-l)")
                .set("background", "var(--lumo-base-color)");

        return section;
    }

    /**
     * Öffnet den Dialog zum Bearbeiten eines Projekts.
     *
     * <p>Admins dürfen Projektleitungen frei verwalten. Projektleitungen dürfen
     * eigene Projekte bearbeiten, verändern die Projektleitungszuordnung aber
     * nicht über diesen Dialog.</p>
     */
    private void openProjectDialog(Project project) {
        if (!projectService.canManageProject(project, currentUser)) {
            Notification.show("Sie dürfen dieses Projekt nicht bearbeiten.");
            return;
        }

        List<Tenant> tenantCandidates = tenantService.findAll();
        List<User> projectLeadCandidates = loadProjectLeadCandidatesForProjectDialog(project);
        List<User> employeeCandidates = userService.findEmployeeCandidates();

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Projekt bearbeiten");

        TextField nameField = new TextField("Projekt");
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setValue(safe(project.getName()));

        ComboBox<Tenant> tenantField = new ComboBox<>("Mandant");
        tenantField.setItems(tenantCandidates);
        tenantField.setItemLabelGenerator(this::formatTenant);
        tenantField.setWidthFull();
        tenantField.setRequiredIndicatorVisible(true);
        tenantField.setEnabled(projectService.canManageProject(project, currentUser));

        Tenant selectedTenant = matchTenantFromCandidates(project.getTenant(), tenantCandidates);
        if (selectedTenant != null) {
            tenantField.setValue(selectedTenant);
        }

        MultiSelectComboBox<User> projectLeadsField = new MultiSelectComboBox<>("Projektleitung");
        projectLeadsField.setItems(projectLeadCandidates);
        projectLeadsField.setItemLabelGenerator(User::getUsername);
        projectLeadsField.setWidthFull();
        projectLeadsField.setRequiredIndicatorVisible(true);
        projectLeadsField.setEnabled(isAdmin());
        projectLeadsField.setValue(determineInitialProjectLeadSelection(project, projectLeadCandidates));

        if (!isAdmin()) {
            projectLeadsField.setHelperText(
                    "Projektleitungen können diese Zuordnung ansehen, aber nicht frei verändern."
            );
        }

        MultiSelectComboBox<User> employeesField = new MultiSelectComboBox<>("Mitarbeitende");
        employeesField.setItems(employeeCandidates);
        employeesField.setItemLabelGenerator(User::getUsername);
        employeesField.setWidthFull();
        employeesField.setEnabled(projectService.canManageProject(project, currentUser));
        employeesField.setValue(matchUsersFromCandidates(project.getEmployees(), employeeCandidates));

        TextArea descriptionField = new TextArea("Bemerkung");
        descriptionField.setWidthFull();
        descriptionField.setMinHeight("120px");
        descriptionField.setValue(safe(project.getDescription()));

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
                    project,
                    projectLeadsField.getValue()
            );

            try {
                projectService.updateProject(
                        project.getId(),
                        nameField.getValue(),
                        normalizeOptionalText(descriptionField.getValue()),
                        project.getStatus(),
                        tenantField.getValue(),
                        projectLeadsToSave,
                        employeesField.getValue(),
                        currentUser
                );

                Notification.show("Projekt wurde aktualisiert.");

                dialog.close();
                reloadProjectDetails(project.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
                "Soll das Projekt \"" + project.getName() + "\" wirklich auf \"Abgeschlossen\" gesetzt werden? "
                        + "Alle zugehörigen Aufgaben werden dabei ebenfalls auf \"Erledigt\" gesetzt."
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button completeButton = new Button("Abgeschlossen setzen", event -> {
            try {
                projectService.completeProject(project.getId(), currentUser);

                Notification.show("Projekt wurde auf Abgeschlossen gesetzt.");

                dialog.close();
                reloadProjectDetails(project.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
                "Soll das Projekt \"" + project.getName() + "\" wirklich archiviert werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button archiveButton = new Button("Archivieren", event -> {
            try {
                projectService.archiveProject(project.getId(), currentUser);

                Notification.show("Projekt wurde archiviert.");

                dialog.close();
                reloadProjectDetails(project.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
                "Soll das Projekt \"" + project.getName() + "\" wirklich wieder auf \"Aktiv\" gesetzt werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button activateButton = new Button("Reaktivieren", event -> {
            try {
                projectService.activateProject(project.getId(), currentUser);

                Notification.show("Projekt wurde reaktiviert.");

                dialog.close();
                reloadProjectDetails(project.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
                "Soll das Projekt \"" + project.getName() + "\" wirklich dauerhaft gelöscht werden? "
                        + "Alle zugehörigen Aufgaben werden dabei ebenfalls gelöscht."
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                projectService.deleteProject(project.getId(), currentUser);

                Notification.show("Projekt wurde gelöscht.");

                dialog.close();
                UI.getCurrent().navigate(ProjectView.class);
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
            }
        });

        deleteButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, deleteButton);

        dialog.open();
    }

    private void reloadProjectDetails(Long projectId) {
        Project updatedProject = projectService.findVisibleProjectById(projectId, currentUser)
                .orElse(null);

        if (updatedProject == null) {
            Notification.show("Das Projekt wurde nicht gefunden oder darf nicht mehr angezeigt werden.");
            UI.getCurrent().navigate(ProjectView.class);
            return;
        }

        showProjectDetails(updatedProject);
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
            Notification.show("Bitte geben Sie ein Projekt ein.");
            return false;
        }

        if (requiresTenant && tenantField.getValue() == null) {
            Notification.show("Bitte wählen Sie einen Mandanten aus.");
            return false;
        }

        if (requiresProjectLead
                && (projectLeadsField.getValue() == null || projectLeadsField.getValue().isEmpty())) {
            Notification.show("Bitte wählen Sie mindestens eine Projektleitung aus.");
            return false;
        }

        if (hasOverlappingUsers(projectLeadsField.getValue(), employeesField.getValue())) {
            Notification.show(
                    "Ein Benutzer darf in demselben Projekt nicht gleichzeitig Projektleitung und Mitarbeitender sein."
            );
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

    private List<User> loadProjectLeadCandidatesForProjectDialog(Project project) {
        if (isAdmin()) {
            return userService.findProjectLeadCandidates();
        }

        if (isProjectLead()
                && project.getProjectLeads() != null
                && !project.getProjectLeads().isEmpty()) {
            return project.getProjectLeads()
                    .stream()
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(
                            this::safeUsername,
                            String.CASE_INSENSITIVE_ORDER
                    ))
                    .toList();
        }

        if (isProjectLead()) {
            return List.of(currentUser);
        }

        return List.of();
    }

    private Set<User> determineInitialProjectLeadSelection(
            Project project,
            List<User> projectLeadCandidates
    ) {
        Set<User> selectedProjectLeads = matchUsersFromCandidates(
                project.getProjectLeads(),
                projectLeadCandidates
        );

        if (!selectedProjectLeads.isEmpty()) {
            return selectedProjectLeads;
        }

        if (isProjectLead()) {
            User currentUserCandidate = matchUserFromCandidates(currentUser, projectLeadCandidates);

            if (currentUserCandidate != null) {
                return Set.of(currentUserCandidate);
            }

            return Set.of(currentUser);
        }

        return selectedProjectLeads;
    }

    private Set<User> determineProjectLeadsForSave(Project project, Set<User> selectedProjectLeads) {
        if (isAdmin()) {
            return copyUsers(selectedProjectLeads);
        }

        if (isProjectLead()) {
            Set<User> existingProjectLeads = copyUsers(project.getProjectLeads());

            if (existingProjectLeads.isEmpty()) {
                return Set.of(currentUser);
            }

            return existingProjectLeads;
        }

        return Set.of();
    }

    private void applyWrappingTextStyle(HasStyle component) {
        component.getStyle()
                .set("max-width", "100%")
                .set("min-width", "0")
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere")
                .set("word-break", "break-word");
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

    private boolean isAdmin() {
        return currentUser != null && currentUser.getRole() == Role.ADMIN;
    }

    private boolean isProjectLead() {
        return currentUser != null && currentUser.getRole() == Role.PROJECT_LEAD;
    }

    private Long parseProjectId(String projectIdParameter) {
        if (projectIdParameter == null || projectIdParameter.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(projectIdParameter);
        } catch (NumberFormatException exception) {
            return null;
        }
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
                if (Objects.equals(selectedUser.getId(), candidate.getId())) {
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
        VerticalLayout content = new VerticalLayout(
                createRequiredFieldsNote(),
                formLayout
        );

        content.setPadding(false);
        content.setSpacing(true);
        content.setWidth("min(700px, 90vw)");

        return content;
    }

    private String formatTaskTitle(Task task) {
        if (task == null || task.getTitle() == null || task.getTitle().isBlank()) {
            return "-";
        }

        return task.getTitle();
    }

    private String formatTaskStatus(TaskStatus status) {
        if (status == null) {
            return "-";
        }

        return status.getDisplayName();
    }

    private String formatTaskCount(long taskCount) {
        return String.valueOf(taskCount);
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

    private String formatDescription(String description) {
        if (description == null || description.isBlank()) {
            return "Für dieses Projekt wurde keine Beschreibung hinterlegt.";
        }

        return description;
    }

    private String formatValue(Object value) {
        if (value == null) {
            return "-";
        }

        return value.toString();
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
}