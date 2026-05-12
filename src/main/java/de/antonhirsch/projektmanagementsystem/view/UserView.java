package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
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
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.entity.UserStatus;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Stellt die Benutzerübersicht und Benutzerverwaltung bereit.
 *
 * <p>Die View zeigt Benutzerkonten mit Suche, Filterung und rollenabhängigen
 * Aktionen. Verwaltungsfunktionen werden zusätzlich über den UserService
 * abgesichert.</p>
 */
@Route(value = "users", layout = MainLayout.class)
@PageTitle("Benutzer | Projektmanagementsystem")
@PermitAll
public class UserView extends VerticalLayout {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final String GRID_ID_COLUMN_WIDTH = "80px";
    private static final String GRID_STANDARD_COLUMN_WIDTH = "180px";
    private static final String GRID_FIXED_COLUMN_WIDTH = "170px";

    /**
     * View-interner Filter für die technische Login-Freigabe eines Benutzers.
     */
    private enum LoginFilter {

        ALL("Alle"),
        ACTIVE("Aktiv"),
        LOCKED("Gesperrt");

        private final String displayName;

        LoginFilter(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private final UserService userService;
    private final transient AuthenticationContext authenticationContext;

    private final Grid<User> userGrid = new Grid<>(User.class, false);

    private final TextField searchField = new TextField("Suche");
    private final Button filterButton = new Button("Filter");
    private final Button resetFilterButton = new Button("Filter zurücksetzen");

    private Role selectedRoleFilter;
    private LoginFilter selectedLoginFilter = LoginFilter.ALL;
    private UserStatus selectedStatusFilter;

    private final User currentUser;

    public UserView(UserService userService, AuthenticationContext authenticationContext) {
        this.userService = userService;
        this.authenticationContext = authenticationContext;
        this.currentUser = loadCurrentUser();

        configureLayout();
        configureFilters();
        configureGrid();

        add(createHeader(), userGrid);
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
        searchField.setPlaceholder("ID oder Benutzer");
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
        resetFilterButton.addClickListener(event -> resetUserFilters());
    }

    private Component createHeader() {
        H2 title = new H2("Benutzerverwaltung");
        title.getStyle().set("margin", "0");

        HorizontalLayout titleRow = new HorizontalLayout(title);
        titleRow.setWidthFull();
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);
        titleRow.expand(title);

        if (userService.canManageUsers(currentUser)) {
            Button createUserButton = new Button(
                    "Benutzer anlegen",
                    event -> openUserDialog(null)
            );
            createUserButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            titleRow.add(createUserButton);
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
        userGrid.setWidthFull();
        userGrid.setHeightFull();
        userGrid.getStyle()
                .set("min-width", "0")
                .set("max-width", "100%");

        userGrid.addColumn(User::getId)
                .setHeader("ID")
                .setWidth(GRID_ID_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<Span, User>(
                        user -> createGridTextSpan(safe(user.getUsername()))
                ))
                .setHeader("Benutzer")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(user -> safe(user.getUsername()))
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<Span, User>(
                        user -> createGridTextSpan(formatRole(user.getRole()))
                ))
                .setHeader("Rolle")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(user -> formatRole(user.getRole()))
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<Span, User>(
                        user -> createGridTextSpan(formatLoginStatus(user))
                ))
                .setHeader("Login")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(this::formatLoginStatus)
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<Span, User>(
                        user -> createGridTextSpan(formatDateTime(getLatestUserDate(user)))
                ))
                .setHeader("Letzte Änderung")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(user -> {
                    LocalDateTime latestDate = getLatestUserDate(user);
                    return latestDate != null ? latestDate : LocalDateTime.MIN;
                })
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<Span, User>(
                        user -> createGridTextSpan(formatUserStatus(user.getStatus()))
                ))
                .setHeader("Status")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(user -> getUserStatusSortValue(user.getStatus()))
                .setSortable(true);

        userGrid.addColumn(new ComponentRenderer<>(this::createActionMenu))
                .setHeader("Aktionen")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0);

        userGrid.addItemDoubleClickListener(event -> navigateToUserDetails(event.getItem()));
    }

    private MenuBar createActionMenu(User user) {
        MenuBar menuBar = new MenuBar();
        menuBar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        menuBar.setWidth("48px");

        MenuItem actionsItem = menuBar.addItem("...");
        actionsItem.getElement().setProperty("title", "Aktionen");

        actionsItem.getSubMenu().addItem(
                "Details anzeigen",
                event -> navigateToUserDetails(user)
        );

        if (!userService.canManageUsers(currentUser)) {
            return menuBar;
        }

        actionsItem.getSubMenu().addItem(
                "Bearbeiten",
                event -> openUserDialog(user)
        );

        if (!isSameUser(user, currentUser)) {
            actionsItem.getSubMenu().addItem(
                    "Löschen",
                    event -> openDeleteDialog(user)
            );
        }

        return menuBar;
    }

    private void navigateToUserDetails(User user) {
        if (user == null || user.getId() == null) {
            showError("Der Benutzer konnte nicht geöffnet werden.");
            return;
        }

        UI.getCurrent().navigate(
                UserDetailView.class,
                new RouteParameters("userId", user.getId().toString())
        );
    }

    private void refreshGrid() {
        if (!userService.canViewUsers(currentUser)) {
            userGrid.setItems(List.of());
            return;
        }

        List<User> filteredUsers = userService.findFilteredUsers(
                        searchField.getValue(),
                        selectedRoleFilter,
                        selectedStatusFilter
                )
                .stream()
                .filter(this::matchesLoginFilter)
                .sorted(Comparator.comparing(
                        User::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .toList();

        userGrid.setItems(filteredUsers);
    }

    private void openFilterDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Benutzer filtern");
        dialog.setWidth("500px");

        ComboBox<Role> roleFilter = new ComboBox<>("Rolle");
        roleFilter.setItems(Role.values());
        roleFilter.setItemLabelGenerator(Role::getDisplayName);
        roleFilter.setClearButtonVisible(true);
        roleFilter.setValue(selectedRoleFilter);
        roleFilter.setPlaceholder("Alle");

        ComboBox<LoginFilter> loginFilter = new ComboBox<>("Login");
        loginFilter.setItems(LoginFilter.values());
        loginFilter.setItemLabelGenerator(LoginFilter::getDisplayName);
        loginFilter.setClearButtonVisible(false);
        loginFilter.setValue(selectedLoginFilter != null ? selectedLoginFilter : LoginFilter.ALL);

        ComboBox<UserStatus> statusFilter = new ComboBox<>("Status");
        statusFilter.setItems(UserStatus.values());
        statusFilter.setItemLabelGenerator(UserStatus::getDisplayName);
        statusFilter.setClearButtonVisible(true);
        statusFilter.setValue(selectedStatusFilter);
        statusFilter.setPlaceholder("Alle");

        FormLayout formLayout = createTwoColumnFormLayout(
                roleFilter,
                loginFilter,
                statusFilter
        );
        formLayout.setColspan(statusFilter, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button applyButton = new Button("Anwenden", event -> {
            selectedRoleFilter = roleFilter.getValue();
            selectedLoginFilter = loginFilter.getValue() != null
                    ? loginFilter.getValue()
                    : LoginFilter.ALL;
            selectedStatusFilter = statusFilter.getValue();

            dialog.close();
            refreshGrid();
        });
        applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(createDialogContent(formLayout));
        dialog.getFooter().add(cancelButton, applyButton);
        dialog.open();
    }

    private boolean matchesLoginFilter(User user) {
        LoginFilter effectiveLoginFilter = selectedLoginFilter != null
                ? selectedLoginFilter
                : LoginFilter.ALL;

        return switch (effectiveLoginFilter) {
            case ALL -> true;
            case ACTIVE -> user != null && user.isLoginAllowed();
            case LOCKED -> user != null && !user.isLoginAllowed();
        };
    }

    private void resetUserFilters() {
        selectedRoleFilter = null;
        selectedLoginFilter = LoginFilter.ALL;
        selectedStatusFilter = null;

        searchField.clear();
        refreshGrid();
    }

    /**
     * Öffnet den Dialog zum Anlegen oder Bearbeiten eines Benutzers.
     *
     * <p>Neue Passwörter werden nicht in der View gehasht, sondern an den
     * UserService übergeben. Dort erfolgt die zentrale Passwortverarbeitung.</p>
     */
    private void openUserDialog(User user) {
        if (!userService.canManageUsers(currentUser)) {
            showError("Sie dürfen Benutzer nicht verwalten.");
            return;
        }

        boolean isNewUser = user == null || user.getId() == null;

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(isNewUser ? "Benutzer anlegen" : "Benutzer bearbeiten");

        TextField usernameField = new TextField("Benutzer");
        usernameField.setWidthFull();
        usernameField.setMaxLength(150);
        usernameField.setRequiredIndicatorVisible(true);

        PasswordField passwordField = new PasswordField(isNewUser ? "Passwort" : "Neues Passwort");
        passwordField.setWidthFull();
        passwordField.setRequiredIndicatorVisible(isNewUser);

        ComboBox<Role> roleField = new ComboBox<>("Rolle");
        roleField.setItems(Role.values());
        roleField.setItemLabelGenerator(Role::getDisplayName);
        roleField.setWidthFull();
        roleField.setRequiredIndicatorVisible(true);

        ComboBox<UserStatus> statusField = new ComboBox<>("Status");
        statusField.setItems(UserStatus.values());
        statusField.setItemLabelGenerator(UserStatus::getDisplayName);
        statusField.setWidthFull();
        statusField.setRequiredIndicatorVisible(true);

        Checkbox enabledField = new Checkbox("Login aktiv");

        TextArea notesField = new TextArea("Bemerkungen");
        notesField.setWidthFull();
        notesField.setMaxLength(2000);
        notesField.setMinHeight("100px");

        statusField.addValueChangeListener(event ->
                updateEnabledFieldByStatus(event.getValue(), enabledField)
        );

        if (isNewUser) {
            roleField.setValue(Role.EMPLOYEE);
            statusField.setValue(UserStatus.AVAILABLE);
            enabledField.setValue(true);
        } else {
            usernameField.setValue(safe(user.getUsername()));
            roleField.setValue(user.getRole() != null ? user.getRole() : Role.EMPLOYEE);
            statusField.setValue(user.getStatus() != null ? user.getStatus() : UserStatus.AVAILABLE);
            enabledField.setValue(user.isEnabled());
            notesField.setValue(safe(user.getNotes()));
            passwordField.setPlaceholder("Leer lassen, um das Passwort nicht zu ändern");
        }

        updateEnabledFieldByStatus(statusField.getValue(), enabledField);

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
            if (!isUserFormValid(usernameField, passwordField, roleField, statusField, isNewUser)) {
                return;
            }

            try {
                String username = usernameField.getValue().trim();

                String passwordForService = isNewUser
                        ? passwordField.getValue()
                        : normalizeOptionalPassword(passwordField.getValue());

                if (isNewUser) {
                    userService.createUser(
                            username,
                            passwordForService,
                            roleField.getValue(),
                            statusField.getValue(),
                            enabledField.getValue(),
                            normalizeOptionalText(notesField.getValue()),
                            currentUser
                    );

                    showSuccess("Benutzer wurde angelegt.");
                } else {
                    userService.updateUser(
                            user.getId(),
                            username,
                            passwordForService,
                            roleField.getValue(),
                            statusField.getValue(),
                            enabledField.getValue(),
                            normalizeOptionalText(notesField.getValue()),
                            currentUser
                    );

                    showSuccess("Benutzer wurde aktualisiert.");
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

    private boolean isUserFormValid(
            TextField usernameField,
            PasswordField passwordField,
            ComboBox<Role> roleField,
            ComboBox<UserStatus> statusField,
            boolean requiresPassword
    ) {
        if (usernameField.getValue() == null || usernameField.getValue().isBlank()) {
            showError("Bitte geben Sie einen Benutzer ein.");
            return false;
        }

        if (requiresPassword && (passwordField.getValue() == null || passwordField.getValue().isBlank())) {
            showError("Bitte geben Sie ein Passwort ein.");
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
                showSuccess("Benutzer wurde gelöscht.");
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

    private User loadCurrentUser() {
        UserDetails userDetails = authenticationContext
                .getAuthenticatedUser(UserDetails.class)
                .orElseThrow(() -> new IllegalStateException("Es ist kein Benutzer angemeldet."));

        return userService.findByUsername(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException(
                        "Der angemeldete Benutzer wurde nicht in der Datenbank gefunden."
                ));
    }

    private LocalDateTime getLatestUserDate(User user) {
        if (user == null) {
            return null;
        }

        if (user.getUpdatedAt() != null) {
            return user.getUpdatedAt();
        }

        return user.getCreatedAt();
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

    private String formatUserName(User user) {
        if (user == null) {
            return "-";
        }

        if (user.getUsername() == null || user.getUsername().isBlank()) {
            return "Benutzer " + formatValue(user.getId());
        }

        return user.getUsername();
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

    private String formatValue(Object value) {
        return value != null ? value.toString() : "-";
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

    private int getUserStatusSortValue(UserStatus status) {
        if (status == UserStatus.AVAILABLE) {
            return 1;
        }

        if (status == UserStatus.VACATION) {
            return 2;
        }

        if (status == UserStatus.SICK) {
            return 3;
        }

        if (status == UserStatus.UNAVAILABLE) {
            return 4;
        }

        if (status == UserStatus.TERMINATED) {
            return 5;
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
