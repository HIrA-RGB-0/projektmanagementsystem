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
import com.vaadin.flow.component.notification.NotificationVariant;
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
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.TenantStatus;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.service.ProjectService;
import de.antonhirsch.projektmanagementsystem.service.TenantService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Stellt die Detailansicht eines einzelnen Mandanten bereit.
 *
 * <p>Die View zeigt Stammdaten, sichtbare Projektzahlen, zugeordnete Projekte
 * und Bemerkungen zu einem Mandanten. Verwaltungsaktionen werden nur angeboten,
 * wenn der aktuell angemeldete Benutzer die dafür benötigten Berechtigungen besitzt.</p>
 */
@Route(value = "tenants/:tenantId", layout = MainLayout.class)
@PageTitle("Mandantendetails | Projektmanagementsystem")
@PermitAll
public class TenantDetailView extends VerticalLayout implements BeforeEnterObserver {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final TenantService tenantService;
    private final UserService userService;
    private final ProjectService projectService;
    private final transient AuthenticationContext authenticationContext;

    private final User currentUser;

    public TenantDetailView(
            TenantService tenantService,
            UserService userService,
            ProjectService projectService,
            AuthenticationContext authenticationContext
    ) {
        this.tenantService = tenantService;
        this.userService = userService;
        this.projectService = projectService;
        this.authenticationContext = authenticationContext;
        this.currentUser = loadCurrentUser();

        configureLayout();
    }

    /**
     * Lädt den Mandanten anhand der URL und prüft die Berechtigung für die Mandantenansicht.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (!tenantService.canViewTenants(currentUser)) {
            showError("Sie dürfen die Mandantenverwaltung nicht öffnen.");
            event.rerouteTo(TenantView.class);
            return;
        }

        String tenantIdParameter = event.getRouteParameters()
                .get("tenantId")
                .orElse(null);

        Long tenantId = parseTenantId(tenantIdParameter);

        if (tenantId == null) {
            showError("Die Mandanten-ID ist ungültig.");
            event.rerouteTo(TenantView.class);
            return;
        }

        Tenant tenant = tenantService.findById(tenantId).orElse(null);

        if (tenant == null) {
            showError("Der Mandant wurde nicht gefunden.");
            event.rerouteTo(TenantView.class);
            return;
        }

        showTenantDetails(tenant);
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

    private void showTenantDetails(Tenant tenant) {
        removeAll();

        List<Project> visibleTenantProjects = loadTenantProjects(tenant);

        VerticalLayout content = new VerticalLayout(
                createHeader(tenant),
                createTenantDataSection(tenant),
                createProjectCountSection(visibleTenantProjects),
                createNotesSection(tenant)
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

    private Component createHeader(Tenant tenant) {
        H2 title = new H2(formatTenantName(tenant));
        title.getStyle()
                .set("margin", "0")
                .set("line-height", "1.25");

        applyWrappingTextStyle(title);

        Button backButton = new Button(
                "Zurück zur Übersicht",
                event -> UI.getCurrent().navigate(TenantView.class)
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

        VerticalLayout header = new VerticalLayout(titleRow, createActionRow(tenant));
        header.setWidthFull();
        header.setPadding(false);
        header.setSpacing(true);

        return header;
    }

    private HorizontalLayout createActionRow(Tenant tenant) {
        HorizontalLayout actionRow = new HorizontalLayout();
        actionRow.setWidthFull();
        actionRow.setAlignItems(FlexComponent.Alignment.CENTER);

        actionRow.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-s)")
                .set("min-width", "0");

        if (!tenantService.canManageTenants(currentUser)) {
            return actionRow;
        }

        Button editButton = new Button("Bearbeiten", event -> openTenantDialog(tenant));
        editButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        actionRow.add(editButton);

        Button deleteButton = new Button("Löschen", event -> openDeleteDialog(tenant));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        actionRow.add(deleteButton);

        return actionRow;
    }

    private VerticalLayout createTenantDataSection(Tenant tenant) {
        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Mandanten-ID", formatValue(tenant.getId())),
                createInfoBlock("Mandant", formatTenantName(tenant)),
                createInfoBlock("Status", formatTenantStatus(tenant.getStatus()))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Erstellt am", formatDateTime(tenant.getCreatedAt())),
                createInfoBlock("Zuletzt bearbeitet am", formatDateTime(tenant.getUpdatedAt()))
        );

        return createSection("Mandantendaten", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createProjectCountSection(List<Project> visibleProjects) {
        long totalProjects = visibleProjects.size();
        long activeProjects = countProjectsByStatus(visibleProjects, ProjectStatus.ACTIVE);
        long completedProjects = countProjectsByStatus(visibleProjects, ProjectStatus.COMPLETED);
        long archivedProjects = countProjectsByStatus(visibleProjects, ProjectStatus.ARCHIVED);

        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Sichtbare Projekte gesamt", formatValue(totalProjects)),
                createInfoBlock("Sichtbare Projekte aktiv", formatValue(activeProjects))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Sichtbare Projekte abgeschlossen", formatValue(completedProjects)),
                createInfoBlock("Sichtbare Projekte archiviert", formatValue(archivedProjects))
        );

        return createSection(
                "Projektübersicht",
                createTwoColumnLayout(leftColumn, rightColumn),
                createTenantProjectsTable(visibleProjects)
        );
    }

    private VerticalLayout createNotesSection(Tenant tenant) {
        Paragraph notes = new Paragraph(formatNotes(tenant.getNotes()));

        applyWrappingTextStyle(notes);

        notes.getStyle()
                .set("white-space", "pre-wrap")
                .set("margin", "0")
                .set("max-width", "100%");

        return createSection("Bemerkungen", notes);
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

    /**
     * Öffnet den Dialog zum Bearbeiten eines Mandanten.
     */
    private void openTenantDialog(Tenant tenant) {
        if (!tenantService.canManageTenants(currentUser)) {
            showError("Sie dürfen Mandanten nicht bearbeiten.");
            return;
        }

        if (tenant == null || tenant.getId() == null) {
            showError("Der Mandant konnte nicht geladen werden.");
            return;
        }

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Mandant bearbeiten");

        TextField nameField = new TextField("Mandant");
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setMaxLength(150);
        nameField.setValue(safe(tenant.getName()));

        ComboBox<TenantStatus> statusField = new ComboBox<>("Status");
        statusField.setItems(TenantStatus.values());
        statusField.setItemLabelGenerator(TenantStatus::getDisplayName);
        statusField.setWidthFull();
        statusField.setRequiredIndicatorVisible(true);
        statusField.setValue(tenant.getStatus() != null ? tenant.getStatus() : TenantStatus.AVAILABLE);

        TextArea notesField = new TextArea("Bemerkungen");
        notesField.setWidthFull();
        notesField.setMaxLength(2000);
        notesField.setMinHeight("100px");
        notesField.setValue(safe(tenant.getNotes()));

        FormLayout formLayout = createTwoColumnFormLayout(
                nameField,
                statusField,
                notesField
        );

        formLayout.setColspan(notesField, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button saveButton = new Button("Speichern", event -> {
            if (!isTenantFormValid(nameField, statusField)) {
                return;
            }

            try {
                tenantService.updateTenant(
                        tenant.getId(),
                        nameField.getValue().trim(),
                        statusField.getValue(),
                        normalizeOptionalText(notesField.getValue()),
                        currentUser
                );

                dialog.close();
                reloadTenantDetails(tenant.getId());

                showSuccess("Mandant wurde aktualisiert.");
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
     * Prüft die wichtigsten Eingaben des Mandantenformulars.
     */
    private boolean isTenantFormValid(
            TextField nameField,
            ComboBox<TenantStatus> statusField
    ) {
        if (nameField.getValue() == null || nameField.getValue().isBlank()) {
            showError("Bitte geben Sie einen Mandanten ein.");
            return false;
        }

        if (statusField.getValue() == null) {
            showError("Bitte wählen Sie einen Status aus.");
            return false;
        }

        return true;
    }

    /**
     * Öffnet den Bestätigungsdialog zum Löschen eines Mandanten.
     */
    private void openDeleteDialog(Tenant tenant) {
        if (!tenantService.canManageTenants(currentUser)) {
            showError("Sie dürfen Mandanten nicht löschen.");
            return;
        }

        if (tenant == null || tenant.getId() == null) {
            showError("Der Mandant konnte nicht geladen werden.");
            return;
        }

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Mandant löschen");

        Paragraph message = new Paragraph(
                "Soll der Mandant \"" + formatTenantName(tenant) + "\" wirklich gelöscht werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                tenantService.deleteTenant(tenant.getId(), currentUser);

                dialog.close();

                showSuccess("Mandant wurde gelöscht.");
                UI.getCurrent().navigate(TenantView.class);
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });
        deleteButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, deleteButton);

        dialog.open();
    }

    private void reloadTenantDetails(Long tenantId) {
        if (!tenantService.canViewTenants(currentUser)) {
            showError("Sie dürfen die Mandantenverwaltung nicht mehr öffnen.");
            UI.getCurrent().navigate(TenantView.class);
            return;
        }

        Tenant updatedTenant = tenantService.findById(tenantId).orElse(null);

        if (updatedTenant == null) {
            showError("Der Mandant wurde nicht gefunden.");
            UI.getCurrent().navigate(TenantView.class);
            return;
        }

        showTenantDetails(updatedTenant);
    }

    private Component createTenantProjectsTable(List<Project> projects) {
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

        table.add(createTenantProjectTableRow("Sichtbare Projekte", "Status", true));

        if (projects == null || projects.isEmpty()) {
            table.add(createTenantProjectTableRow("Keine sichtbaren Projekte vorhanden", "-", false));
            return table;
        }

        for (Project project : projects) {
            table.add(createTenantProjectTableRow(
                    formatProject(project),
                    formatProjectStatus(project.getStatus()),
                    false
            ));
        }

        return table;
    }

    private HorizontalLayout createTenantProjectTableRow(
            String projectName,
            String projectStatus,
            boolean header
    ) {
        Span projectSpan = new Span(projectName);
        Span statusSpan = new Span(projectStatus);

        applyWrappingTextStyle(projectSpan);
        applyWrappingTextStyle(statusSpan);

        projectSpan.getStyle()
                .set("flex", "1 1 50%")
                .set("min-width", "0");

        statusSpan.getStyle()
                .set("flex", "1 1 50%")
                .set("min-width", "0");

        if (header) {
            projectSpan.getStyle()
                    .set("font-size", "var(--lumo-font-size-s)")
                    .set("font-weight", "600")
                    .set("color", "var(--lumo-secondary-text-color)");

            statusSpan.getStyle()
                    .set("font-size", "var(--lumo-font-size-s)")
                    .set("font-weight", "600")
                    .set("color", "var(--lumo-secondary-text-color)");
        }

        HorizontalLayout row = new HorizontalLayout(projectSpan, statusSpan);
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

    private List<Project> loadTenantProjects(Tenant tenant) {
        if (tenant == null || tenant.getId() == null) {
            return List.of();
        }

        return projectService.findVisibleProjectsForUser(
                        currentUser,
                        null,
                        null,
                        tenant.getId(),
                        null,
                        null
                )
                .stream()
                .sorted(
                        Comparator.comparingInt((Project project) -> getProjectStatusSortValue(project.getStatus()))
                                .thenComparing(this::safeProjectName, String.CASE_INSENSITIVE_ORDER)
                )
                .toList();
    }

    private long countProjectsByStatus(List<Project> projects, ProjectStatus status) {
        if (projects == null || status == null) {
            return 0;
        }

        return projects.stream()
                .filter(project -> project.getStatus() == status)
                .count();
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

    private Long parseTenantId(String tenantIdParameter) {
        if (tenantIdParameter == null || tenantIdParameter.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(tenantIdParameter);
        } catch (NumberFormatException exception) {
            return null;
        }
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

    private void applyWrappingTextStyle(HasStyle component) {
        component.getStyle()
                .set("max-width", "100%")
                .set("min-width", "0")
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere")
                .set("word-break", "break-word");
    }

    private String formatTenantName(Tenant tenant) {
        if (tenant == null) {
            return "-";
        }

        if (tenant.getName() == null || tenant.getName().isBlank()) {
            return "Mandant " + formatValue(tenant.getId());
        }

        return tenant.getName();
    }

    private String formatTenantStatus(TenantStatus status) {
        if (status == null) {
            return "-";
        }

        return status.getDisplayName();
    }

    private String formatProject(Project project) {
        if (project == null) {
            return "-";
        }

        String projectName = safeProjectName(project);

        if (projectName.isBlank()) {
            return "Projekt " + formatValue(project.getId());
        }

        return projectName;
    }

    private String formatProjectStatus(ProjectStatus status) {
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

    private String formatNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return "Für diesen Mandanten wurden keine Bemerkungen hinterlegt.";
        }

        return notes;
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
}
