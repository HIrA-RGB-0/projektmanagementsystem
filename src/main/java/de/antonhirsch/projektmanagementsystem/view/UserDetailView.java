package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.entity.UserStatus;
import de.antonhirsch.projektmanagementsystem.service.ProjectService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Stellt die Detailansicht eines einzelnen Benutzers bereit.
 *
 * <p>Die View zeigt Stammdaten, Loginstatus, Projektbeteiligungen und Bemerkungen
 * zu einem Benutzer. Verwaltungsaktionen werden nur angeboten, wenn der aktuell
 * angemeldete Benutzer die dafür benötigten Rechte besitzt.</p>
 */
@Route(value = "users/:userId", layout = MainLayout.class)
@PageTitle("Benutzerdetails | Projektmanagementsystem")
@PermitAll
public class UserDetailView extends VerticalLayout implements BeforeEnterObserver {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final UserService userService;
    private final ProjectService projectService;
    private final transient AuthenticationContext authenticationContext;

    private transient User currentUser;

    public UserDetailView(
            UserService userService,
            ProjectService projectService,
            AuthenticationContext authenticationContext
    ) {
        this.userService = userService;
        this.projectService = projectService;
        this.authenticationContext = authenticationContext;

        configureLayout();
    }

    /**
     * Lädt den Benutzer anhand der URL und prüft die Berechtigung für die Benutzeransicht.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        currentUser = loadCurrentUser();

        if (!userService.canViewUsers(currentUser)) {
            showError("Sie dürfen die Benutzerverwaltung nicht öffnen.");
            event.rerouteTo(UserView.class);
            return;
        }

        String userIdParameter = event.getRouteParameters()
                .get("userId")
                .orElse(null);

        Long userId = parseUserId(userIdParameter);

        if (userId == null) {
            showError("Die Benutzer-ID ist ungültig.");
            event.rerouteTo(UserView.class);
            return;
        }

        User detailUser = userService.findById(userId).orElse(null);

        if (detailUser == null) {
            showError("Der Benutzer wurde nicht gefunden.");
            event.rerouteTo(UserView.class);
            return;
        }

        showUserDetails(detailUser);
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

    private void showUserDetails(User user) {
        removeAll();

        VerticalLayout content = new VerticalLayout(
                createHeader(user),
                createUserDataSection(user),
                createProjectParticipationSection(user),
                createNotesSection(user)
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

    private Component createHeader(User user) {
        H2 title = new H2(formatUserName(user));
        title.getStyle()
                .set("margin", "0")
                .set("line-height", "1.25");

        applyWrappingTextStyle(title);

        Button backButton = new Button(
                "Zurück zur Übersicht",
                event -> UI.getCurrent().navigate(UserView.class)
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

        VerticalLayout header = new VerticalLayout(titleRow, createActionRow(user));
        header.setWidthFull();
        header.setPadding(false);
        header.setSpacing(true);

        return header;
    }

    private HorizontalLayout createActionRow(User user) {
        HorizontalLayout actionRow = new HorizontalLayout();
        actionRow.setWidthFull();
        actionRow.setAlignItems(FlexComponent.Alignment.CENTER);

        actionRow.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-s)")
                .set("min-width", "0");

        if (!userService.canManageUsers(currentUser)) {
            return actionRow;
        }

        Button editButton = new Button("Bearbeiten", event -> openUserDialog(user));
        editButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        actionRow.add(editButton);

        if (!isSameUser(user, currentUser)) {
            Button deleteButton = new Button("Löschen", event -> openDeleteDialog(user));
            deleteButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            actionRow.add(deleteButton);
        }

        return actionRow;
    }

    private VerticalLayout createUserDataSection(User user) {
        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Benutzer-ID", formatValue(user.getId())),
                createInfoBlock("Benutzer", formatUserName(user)),
                createInfoBlock("Rolle", formatRole(user.getRole())),
                createInfoBlock("Login", formatLoginStatus(user)),
                createInfoBlock("Status", formatUserStatus(user.getStatus()))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Erstellt am", formatDateTime(user.getCreatedAt())),
                createInfoBlock("Zuletzt bearbeitet am", formatDateTime(user.getUpdatedAt()))
        );

        return createSection("Benutzerdaten", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createProjectParticipationSection(User user) {
        List<Project> visibleProjects = loadVisibleProjects();

        List<Project> projectsAsLead = visibleProjects.stream()
                .filter(project -> containsUser(project.getProjectLeads(), user))
                .toList();

        List<Project> projectsAsEmployee = visibleProjects.stream()
                .filter(project -> containsUser(project.getEmployees(), user))
                .toList();

        VerticalLayout leftColumn = createInfoColumn(
                createInfoBlock("Als Projektleitung", formatProjects(projectsAsLead))
        );

        VerticalLayout rightColumn = createInfoColumn(
                createInfoBlock("Als Mitarbeitender", formatProjects(projectsAsEmployee))
        );

        return createSection("Projektbeteiligung", createTwoColumnLayout(leftColumn, rightColumn));
    }

    private VerticalLayout createNotesSection(User user) {
        Paragraph notes = new Paragraph(formatNotes(user.getNotes()));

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
     * Öffnet den Dialog zum Bearbeiten eines Benutzers.
     *
     * <p>Neue Passwörter werden nicht in der View gehasht, sondern an den
     * UserService übergeben. Dort erfolgt die zentrale Passwortverarbeitung.</p>
     */
    private void openUserDialog(User user) {
        if (!userService.canManageUsers(currentUser)) {
            showError("Sie dürfen Benutzer nicht bearbeiten.");
            return;
        }

        if (user == null || user.getId() == null) {
            showError("Der Benutzer konnte nicht geladen werden.");
            return;
        }

        boolean editsOwnUser = isSameUser(user, currentUser);

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Benutzer bearbeiten");

        TextField usernameField = new TextField("Benutzer");
        usernameField.setRequiredIndicatorVisible(true);
        usernameField.setWidthFull();
        usernameField.setMaxLength(150);
        usernameField.setValue(safe(user.getUsername()));

        PasswordField passwordField = new PasswordField("Neues Passwort");
        passwordField.setWidthFull();
        passwordField.setPlaceholder("Leer lassen, um das Passwort nicht zu ändern");

        ComboBox<Role> roleField = new ComboBox<>("Rolle");
        roleField.setItems(Role.values());
        roleField.setItemLabelGenerator(Role::getDisplayName);
        roleField.setRequiredIndicatorVisible(true);
        roleField.setWidthFull();
        roleField.setValue(user.getRole() != null ? user.getRole() : Role.EMPLOYEE);

        ComboBox<UserStatus> statusField = new ComboBox<>("Status");
        statusField.setItems(UserStatus.values());
        statusField.setItemLabelGenerator(UserStatus::getDisplayName);
        statusField.setRequiredIndicatorVisible(true);
        statusField.setWidthFull();
        statusField.setValue(user.getStatus() != null ? user.getStatus() : UserStatus.AVAILABLE);

        Checkbox enabledField = new Checkbox("Login aktiv");
        enabledField.setValue(user.isEnabled());

        TextArea notesField = new TextArea("Bemerkungen");
        notesField.setWidthFull();
        notesField.setMaxLength(2000);
        notesField.setMinHeight("100px");
        notesField.setValue(safe(user.getNotes()));

        statusField.addValueChangeListener(event -> {
            updateEnabledFieldByStatus(event.getValue(), enabledField);

            if (editsOwnUser) {
                enabledField.setEnabled(false);
            }
        });

        updateEnabledFieldByStatus(statusField.getValue(), enabledField);

        if (editsOwnUser) {
            usernameField.setEnabled(false);
            roleField.setEnabled(false);
            statusField.setEnabled(false);
            enabledField.setEnabled(false);

            usernameField.setHelperText("Der eigene Benutzername wird in dieser Ansicht nicht geändert.");
            roleField.setHelperText("Die eigene Rolle wird geschützt, um einen Berechtigungsverlust zu vermeiden.");
            statusField.setHelperText("Der eigene Status wird geschützt, um eine Selbstsperrung zu vermeiden.");
        }

        FormLayout formLayout = createTwoColumnFormLayout(
                usernameField,
                passwordField,
                roleField,
                statusField,
                enabledField,
                notesField
        );

        formLayout.setColspan(enabledField, 2);
        formLayout.setColspan(notesField, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button saveButton = new Button("Speichern", event -> {
            if (!isUserFormValid(usernameField, roleField, statusField)) {
                return;
            }

            try {
                String usernameForService = editsOwnUser
                        ? user.getUsername()
                        : usernameField.getValue().trim();

                Role roleForService = editsOwnUser
                        ? user.getRole()
                        : roleField.getValue();

                UserStatus statusForService = editsOwnUser
                        ? user.getStatus()
                        : statusField.getValue();

                boolean enabledForService = editsOwnUser
                        ? user.isEnabled()
                        : Boolean.TRUE.equals(enabledField.getValue());

                userService.updateUser(
                        user.getId(),
                        usernameForService,
                        normalizeOptionalPassword(passwordField.getValue()),
                        roleForService,
                        statusForService,
                        enabledForService,
                        normalizeOptionalText(notesField.getValue()),
                        currentUser
                );

                dialog.close();

                currentUser = reloadCurrentUserFromDatabase();
                reloadUserDetails(user.getId());

                showSuccess("Benutzer wurde aktualisiert.");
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
     * Prüft die wichtigsten Eingaben des Benutzerformulars.
     */
    private boolean isUserFormValid(
            TextField usernameField,
            ComboBox<Role> roleField,
            ComboBox<UserStatus> statusField
    ) {
        if (usernameField.getValue() == null || usernameField.getValue().isBlank()) {
            showError("Bitte geben Sie einen Benutzer ein.");
            return false;
        }

        if (roleField.getValue() == null) {
            showError("Bitte wählen Sie eine Rolle aus.");
            return false;
        }

        if (statusField.getValue() == null) {
            showError("Bitte wählen Sie einen Benutzerstatus aus.");
            return false;
        }

        return true;
    }

    /**
     * Ausgeschiedene Benutzer dürfen sich nicht mehr anmelden. Deshalb wird
     * der technische Login in diesem Fall automatisch deaktiviert.
     */
    private void updateEnabledFieldByStatus(UserStatus status, Checkbox enabledField) {
        if (status == UserStatus.TERMINATED) {
            enabledField.setValue(false);
            enabledField.setEnabled(false);
            return;
        }

        enabledField.setEnabled(true);
    }

    private void openDeleteDialog(User user) {
        if (!userService.canManageUsers(currentUser)) {
            showError("Sie dürfen Benutzer nicht löschen.");
            return;
        }

        if (user == null || user.getId() == null) {
            showError("Der Benutzer konnte nicht geladen werden.");
            return;
        }

        if (isSameUser(user, currentUser)) {
            showError("Der aktuell angemeldete Benutzer kann sich nicht selbst löschen.");
            return;
        }

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Benutzer löschen");

        Paragraph message = new Paragraph(
                "Soll der Benutzer \"" + formatUserName(user) + "\" wirklich gelöscht werden?"
        );

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button deleteButton = new Button("Löschen", event -> {
            try {
                userService.deleteUser(user.getId(), currentUser);

                dialog.close();

                showSuccess("Benutzer wurde gelöscht.");
                UI.getCurrent().navigate(UserView.class);
            } catch (IllegalArgumentException exception) {
                showError(exception.getMessage());
            }
        });

        deleteButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_ERROR);

        dialog.add(message);
        dialog.getFooter().add(cancelButton, deleteButton);

        dialog.open();
    }

    private void reloadUserDetails(Long userId) {
        if (!userService.canViewUsers(currentUser)) {
            showError("Sie dürfen die Benutzerverwaltung nicht mehr öffnen.");
            UI.getCurrent().navigate(UserView.class);
            return;
        }

        User updatedUser = userService.findById(userId).orElse(null);

        if (updatedUser == null) {
            showError("Der Benutzer wurde nicht gefunden.");
            UI.getCurrent().navigate(UserView.class);
            return;
        }

        showUserDetails(updatedUser);
    }

    private List<Project> loadVisibleProjects() {
        if (currentUser == null) {
            return List.of();
        }

        return projectService.findVisibleProjectsForUser(
                currentUser,
                null,
                null,
                null,
                null,
                null
        );
    }

    private boolean containsUser(Set<User> users, User user) {
        if (users == null || users.isEmpty() || user == null || user.getId() == null) {
            return false;
        }

        return users.stream()
                .anyMatch(candidate -> Objects.equals(candidate.getId(), user.getId()));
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

    private User reloadCurrentUserFromDatabase() {
        if (currentUser != null && currentUser.getId() != null) {
            return userService.findById(currentUser.getId())
                    .orElseGet(this::loadCurrentUser);
        }

        return loadCurrentUser();
    }

    private Long parseUserId(String userIdParameter) {
        if (userIdParameter == null || userIdParameter.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(userIdParameter);
        } catch (NumberFormatException exception) {
            return null;
        }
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

    private void applyWrappingTextStyle(HasStyle component) {
        component.getStyle()
                .set("max-width", "100%")
                .set("min-width", "0")
                .set("white-space", "normal")
                .set("overflow-wrap", "anywhere")
                .set("word-break", "break-word");
    }

    private String formatUserName(User user) {
        if (user == null) {
            return "-";
        }

        if (user.getUsername() == null || user.getUsername().isBlank()) {
            return "Benutzer " + formatValue(user.getId());
        }

        return user.getUsername();
    }

    private String formatProjects(List<Project> projects) {
        if (projects == null || projects.isEmpty()) {
            return "-";
        }

        return String.join(", ",
                projects.stream()
                        .map(this::formatProject)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList()
        );
    }

    private String formatProject(Project project) {
        if (project == null) {
            return "-";
        }

        if (project.getName() == null || project.getName().isBlank()) {
            return "Projekt " + formatValue(project.getId());
        }

        return project.getName();
    }

    private String formatRole(Role role) {
        if (role == null) {
            return "-";
        }

        return role.getDisplayName();
    }

    private String formatUserStatus(UserStatus status) {
        if (status == null) {
            return "-";
        }

        return status.getDisplayName();
    }

    private String formatLoginStatus(User user) {
        if (user == null) {
            return "-";
        }

        return user.isLoginAllowed() ? "Aktiv" : "Gesperrt";
    }

    private String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            return "-";
        }

        return dateTime.format(DATE_TIME_FORMATTER);
    }

    private String formatNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return "Für diesen Benutzer wurden keine Bemerkungen hinterlegt.";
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

    /**
     * Passwörter werden bewusst nicht getrimmt, da Leerzeichen Teil eines
     * gültigen Passworts sein können.
     */
    private String normalizeOptionalPassword(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value;
    }

    private String safe(String value) {
        return value != null ? value : "";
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
