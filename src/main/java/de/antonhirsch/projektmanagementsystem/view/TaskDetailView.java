package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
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
import java.util.List;
import java.util.Objects;

/**
 * Stellt die Detailansicht einer einzelnen Aufgabe bereit.
 *
 * <p>Aufgaben besitzen keine direkte Benutzerzuordnung. Sichtbarkeit und
 * Bearbeitungsrechte ergeben sich aus dem zugehörigen Projekt und werden über
 * die Service-Schicht geprüft.</p>
 */
@Route(value = "tasks/:taskId", layout = MainLayout.class)
@PageTitle("Aufgabendetails | Projektmanagementsystem")
@PermitAll
public class TaskDetailView extends VerticalLayout implements BeforeEnterObserver {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final TaskService taskService;
    private final ProjectService projectService;
    private final UserService userService;
    private final transient AuthenticationContext authenticationContext;

    private final User currentUser;

    public TaskDetailView(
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
    }

    /**
     * Lädt die Aufgabe anhand der URL und prüft die Sichtbarkeit für den aktuellen Benutzer.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String taskIdParameter = event.getRouteParameters()
                .get("taskId")
                .orElse(null);

        Long taskId = parseTaskId(taskIdParameter);

        if (taskId == null) {
            Notification.show("Die Aufgaben-ID ist ungültig.");
            event.rerouteTo(TaskView.class);
            return;
        }

        Task task = taskService.findVisibleTaskById(taskId, currentUser)
                .orElse(null);

        if (task == null) {
            Notification.show("Die Aufgabe wurde nicht gefunden oder darf nicht angezeigt werden.");
            event.rerouteTo(TaskView.class);
            return;
        }

        showTaskDetails(task);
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

    private void showTaskDetails(Task task) {
        removeAll();

        VerticalLayout content = new VerticalLayout(
                createHeader(task),
                createTaskDataSection(task),
                createDescriptionSection(task)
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

    private Component createHeader(Task task) {
        H2 title = new H2(formatValue(task.getTitle()));
        title.getStyle()
                .set("margin", "0")
                .set("line-height", "1.25");

        applyWrappingTextStyle(title);

        Button backButton = new Button(
                "Zurück zur Übersicht",
                event -> UI.getCurrent().navigate(TaskView.class)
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

        VerticalLayout header = new VerticalLayout(titleRow, createActionRow(task));
        header.setWidthFull();
        header.setPadding(false);
        header.setSpacing(true);

        return header;
    }

    private HorizontalLayout createActionRow(Task task) {
        HorizontalLayout actionRow = new HorizontalLayout();
        actionRow.setWidthFull();
        actionRow.setAlignItems(FlexComponent.Alignment.CENTER);

        actionRow.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-s)")
                .set("min-width", "0");

        if (!taskService.canManageTask(task, currentUser)) {
            return actionRow;
        }

        Button editButton = new Button("Bearbeiten", event -> openTaskDialog(task));
        editButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        actionRow.add(editButton);

        if (task.getStatus() != TaskStatus.OPEN) {
            Button reopenButton = new Button(
                    "Offen setzen",
                    event -> openStatusChangeDialog(
                            task,
                            TaskStatus.OPEN,
                            "Aufgabe offen setzen",
                            "Offen setzen",
                            "Aufgabe wurde offen gesetzt."
                    )
            );
            reopenButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            actionRow.add(reopenButton);
        }

        if (task.getStatus() != TaskStatus.IN_PROGRESS) {
            Button inProgressButton = new Button(
                    "In Bearbeitung setzen",
                    event -> openStatusChangeDialog(
                            task,
                            TaskStatus.IN_PROGRESS,
                            "Aufgabe in Bearbeitung setzen",
                            "In Bearbeitung setzen",
                            "Aufgabe wurde in Bearbeitung gesetzt."
                    )
            );
            inProgressButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            actionRow.add(inProgressButton);
        }

        if (task.getStatus() != TaskStatus.DONE) {
            Button completeButton = new Button(
                    "Erledigt setzen",
                    event -> openStatusChangeDialog(
                            task,
                            TaskStatus.DONE,
                            "Aufgabe erledigt setzen",
                            "Erledigt setzen",
                            "Aufgabe wurde erledigt gesetzt."
                    )
            );
            completeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            actionRow.add(completeButton);
        }

        Button deleteButton = new Button("Löschen", event -> openDeleteDialog(task));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        actionRow.add(deleteButton);

        return actionRow;
    }

    private VerticalLayout createTaskDataSection(Task task) {
        Project project = task.getProject();
        Tenant tenant = project != null ? project.getTenant() : null;

        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Aufgaben-ID", formatValue(task.getId())),
                createInfoBlock("Aufgabe", formatValue(task.getTitle())),
                createInfoBlock("Mandant", formatTenant(tenant)),
                createInfoBlock("Projekt", formatProject(project)),
                createInfoBlock("Status", formatTaskStatus(task.getStatus()))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Erstellt am", formatDateTime(task.getCreatedAt())),
                createInfoBlock("Zuletzt bearbeitet am", formatDateTime(task.getUpdatedAt())),
                createInfoBlock("Erledigt am", formatDateTime(task.getCompletedAt()))
        );

        return createSection("Aufgabendaten", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createDescriptionSection(Task task) {
        Paragraph description = new Paragraph(formatDescription(task.getDescription()));

        applyWrappingTextStyle(description);

        description.getStyle()
                .set("white-space", "pre-wrap")
                .set("margin", "0")
                .set("max-width", "100%");

        return createSection("Beschreibung", description);
    }

    /**
     * Öffnet den Dialog zum Bearbeiten einer Aufgabe.
     *
     * <p>Die auswählbaren Projekte richten sich nach den Berechtigungen des
     * angemeldeten Benutzers. Mitarbeitende können die Projektzuordnung
     * bestehender Aufgaben nicht frei verändern.</p>
     */
    private void openTaskDialog(Task task) {
        if (!taskService.canManageTask(task, currentUser)) {
            Notification.show("Sie dürfen diese Aufgabe nicht bearbeiten.");
            return;
        }

        List<Project> projectCandidates = new ArrayList<>(loadManageableProjectCandidates());

        if (task.getProject() != null && !containsProject(projectCandidates, task.getProject())) {
            projectCandidates.add(task.getProject());
            projectCandidates.sort(Comparator.comparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER));
        }

        if (projectCandidates.isEmpty()) {
            Notification.show("Es gibt kein Projekt, in dem Sie Aufgaben bearbeiten dürfen.");
            return;
        }

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Aufgabe bearbeiten");
        dialog.setWidth("min(760px, 95vw)");

        TextField titleField = new TextField("Aufgabe");
        titleField.setWidthFull();
        titleField.setRequiredIndicatorVisible(true);
        titleField.setValue(safe(task.getTitle()));

        ComboBox<Project> projectField = new ComboBox<>("Projekt");
        projectField.setItems(projectCandidates);
        projectField.setItemLabelGenerator(this::formatProjectWithTenant);
        projectField.setWidthFull();
        projectField.setRequiredIndicatorVisible(true);
        projectField.setValue(matchProjectFromCandidates(task.getProject(), projectCandidates));

        boolean canChangeProject = taskService.canChangeTaskProject(task, currentUser);
        projectField.setEnabled(canChangeProject);

        if (!canChangeProject) {
            projectField.setHelperText(
                    "Mitarbeitende können die Projektzuordnung bestehender Aufgaben nicht ändern."
            );
        }

        TextArea descriptionField = new TextArea("Beschreibung");
        descriptionField.setWidthFull();
        descriptionField.setMinHeight("140px");
        descriptionField.setValue(safe(task.getDescription()));

        FormLayout formLayout = createTwoColumnFormLayout(titleField, projectField, descriptionField);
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

                taskService.updateTask(
                        task.getId(),
                        titleField.getValue(),
                        normalizeOptionalText(descriptionField.getValue()),
                        null,
                        projectToSave,
                        currentUser
                );

                Notification.show("Aufgabe wurde aktualisiert.");

                dialog.close();
                reloadTaskDetails(task.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
            Notification.show("Bitte geben Sie eine Aufgabe ein.");
            return false;
        }

        if (projectField.getValue() == null) {
            Notification.show("Bitte wählen Sie ein Projekt aus.");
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
                "Soll die Aufgabe \"" + safe(task.getTitle()) + "\" wirklich auf \""
                        + formatTaskStatus(targetStatus) + "\" gesetzt werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button statusButton = new Button(buttonText, event -> {
            try {
                taskService.updateStatus(task.getId(), targetStatus, currentUser);

                Notification.show(successMessage);

                dialog.close();
                reloadTaskDetails(task.getId());
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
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
                "Soll die Aufgabe \"" + safe(task.getTitle()) + "\" wirklich gelöscht werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                taskService.deleteTask(task.getId(), currentUser);

                Notification.show("Aufgabe wurde gelöscht.");

                dialog.close();
                UI.getCurrent().navigate(TaskView.class);
            } catch (IllegalArgumentException exception) {
                Notification.show(exception.getMessage());
            }
        });
        deleteButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, deleteButton);

        dialog.open();
    }

    private void reloadTaskDetails(Long taskId) {
        Task updatedTask = taskService.findVisibleTaskById(taskId, currentUser)
                .orElse(null);

        if (updatedTask == null) {
            Notification.show("Die Aufgabe wurde nicht gefunden oder darf nicht mehr angezeigt werden.");
            UI.getCurrent().navigate(TaskView.class);
            return;
        }

        showTaskDetails(updatedTask);
    }

    private List<Project> loadManageableProjectCandidates() {
        return projectService.findVisibleProjectsForUser(
                        currentUser,
                        null,
                        null,
                        null,
                        null,
                        null
                )
                .stream()
                .filter(project -> taskService.canManageTasksInProject(project, currentUser))
                .sorted(Comparator.comparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER))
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

    private Long parseTaskId(String taskIdParameter) {
        if (taskIdParameter == null || taskIdParameter.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(taskIdParameter);
        } catch (NumberFormatException exception) {
            return null;
        }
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

    private boolean containsProject(List<Project> projects, Project selectedProject) {
        if (projects == null || selectedProject == null || selectedProject.getId() == null) {
            return false;
        }

        return projects.stream()
                .anyMatch(project -> Objects.equals(project.getId(), selectedProject.getId()));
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
        valueSpan.getStyle().set("font-weight", "600");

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

    private void applyWrappingTextStyle(HasStyle component) {
        component.getStyle()
                .set("max-width", "100%")
                .set("min-width", "0")
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere")
                .set("word-break", "break-word");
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

    private Paragraph createRequiredFieldsNote() {
        Paragraph note = new Paragraph("Mit * gekennzeichnete Felder sind Pflichtfelder.");
        note.getStyle()
                .set("margin", "0")
                .set("font-size", "var(--lumo-font-size-s)")
                .set("color", "var(--lumo-secondary-text-color)");

        return note;
    }

    private String formatProject(Project project) {
        String projectName = safeProjectName(project);
        return projectName.isBlank() ? "-" : projectName;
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

        return dateTime.format(DATE_TIME_FORMATTER);
    }

    private String formatDescription(String description) {
        if (description == null || description.isBlank()) {
            return "Für diese Aufgabe wurde keine Beschreibung hinterlegt.";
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

    private String safeProjectName(Project project) {
        if (project == null || project.getName() == null) {
            return "";
        }

        return project.getName();
    }
}