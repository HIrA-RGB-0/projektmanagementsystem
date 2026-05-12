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
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.TenantStatus;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.service.TenantService;
import de.antonhirsch.projektmanagementsystem.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Stellt die Mandantenübersicht und Mandantenverwaltung bereit.
 *
 * <p>Die View zeigt Mandanten mit Suche, Filterung, Status und Projektanzahl.
 * Verwaltungsaktionen werden nur angeboten, wenn der aktuell angemeldete
 * Benutzer die dafür benötigten Berechtigungen besitzt.</p>
 */
@Route(value = "tenants", layout = MainLayout.class)
@PageTitle("Mandanten | Projektmanagementsystem")
@PermitAll
public class TenantView extends VerticalLayout {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private static final String GRID_ID_COLUMN_WIDTH = "80px";
    private static final String GRID_STANDARD_COLUMN_WIDTH = "180px";
    private static final String GRID_FIXED_COLUMN_WIDTH = "170px";

    private final TenantService tenantService;
    private final UserService userService;
    private final transient AuthenticationContext authenticationContext;

    private final Grid<Tenant> tenantGrid = new Grid<>(Tenant.class, false);

    private final TextField searchField = new TextField("Suche");
    private final Button filterButton = new Button("Filter");
    private final Button resetFilterButton = new Button("Filter zurücksetzen");

    private Integer selectedMinimumProjectCount;
    private Integer selectedMaximumProjectCount;
    private TenantStatus selectedStatusFilter;

    private final User currentUser;

    public TenantView(
            TenantService tenantService,
            UserService userService,
            AuthenticationContext authenticationContext
    ) {
        this.tenantService = tenantService;
        this.userService = userService;
        this.authenticationContext = authenticationContext;
        this.currentUser = loadCurrentUser();

        configureLayout();
        configureFilters();
        configureGrid();

        add(createHeader(), tenantGrid);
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
        searchField.setPlaceholder("ID oder Mandant");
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
        resetFilterButton.addClickListener(event -> resetTenantFilters());
    }

    private Component createHeader() {
        H2 title = new H2("Mandantenverwaltung");
        title.getStyle().set("margin", "0");

        HorizontalLayout titleRow = new HorizontalLayout(title);
        titleRow.setWidthFull();
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);
        titleRow.expand(title);

        if (tenantService.canManageTenants(currentUser)) {
            Button createTenantButton = new Button(
                    "Mandant anlegen",
                    event -> openTenantDialog(null)
            );
            createTenantButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            titleRow.add(createTenantButton);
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
        tenantGrid.setWidthFull();
        tenantGrid.setHeightFull();
        tenantGrid.getStyle()
                .set("min-width", "0")
                .set("max-width", "100%");

        tenantGrid.addColumn(Tenant::getId)
                .setHeader("ID")
                .setWidth(GRID_ID_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setSortable(true);

        tenantGrid.addColumn(new ComponentRenderer<Span, Tenant>(
                        tenant -> createGridTextSpan(formatTenantName(tenant))
                ))
                .setHeader("Mandant")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(tenant -> safe(tenant.getName()))
                .setSortable(true);

        tenantGrid.addColumn(new ComponentRenderer<Span, Tenant>(
                        tenant -> createGridTextSpan(String.valueOf(getDisplayedProjectCount(tenant)))
                ))
                .setHeader("Anzahl Projekte")
                .setWidth(GRID_STANDARD_COLUMN_WIDTH)
                .setFlexGrow(1)
                .setComparator(this::getDisplayedProjectCount)
                .setSortable(true);

        tenantGrid.addColumn(new ComponentRenderer<Span, Tenant>(
                        tenant -> createGridTextSpan(formatDateTime(getLatestTenantDate(tenant)))
                ))
                .setHeader("Letzte Änderung")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(tenant -> {
                    LocalDateTime latestDate = getLatestTenantDate(tenant);
                    return latestDate != null ? latestDate : LocalDateTime.MIN;
                })
                .setSortable(true);

        tenantGrid.addColumn(new ComponentRenderer<Span, Tenant>(
                        tenant -> createGridTextSpan(formatTenantStatus(tenant.getStatus()))
                ))
                .setHeader("Status")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0)
                .setComparator(tenant -> getTenantStatusSortValue(tenant.getStatus()))
                .setSortable(true);

        tenantGrid.addColumn(new ComponentRenderer<>(this::createActionMenu))
                .setHeader("Aktionen")
                .setWidth(GRID_FIXED_COLUMN_WIDTH)
                .setFlexGrow(0);

        tenantGrid.addItemDoubleClickListener(event -> navigateToTenantDetails(event.getItem()));
    }

    private MenuBar createActionMenu(Tenant tenant) {
        MenuBar menuBar = new MenuBar();
        menuBar.addThemeVariants(MenuBarVariant.LUMO_TERTIARY_INLINE);
        menuBar.setWidth("48px");

        MenuItem actionsItem = menuBar.addItem("...");
        actionsItem.getElement().setProperty("title", "Aktionen");

        actionsItem.getSubMenu().addItem(
                "Details anzeigen",
                event -> navigateToTenantDetails(tenant)
        );

        if (!tenantService.canManageTenants(currentUser)) {
            return menuBar;
        }

        actionsItem.getSubMenu().addItem(
                "Bearbeiten",
                event -> openTenantDialog(tenant)
        );

        actionsItem.getSubMenu().addItem(
                "Löschen",
                event -> openDeleteDialog(tenant)
        );

        return menuBar;
    }

    private void navigateToTenantDetails(Tenant tenant) {
        if (tenant == null || tenant.getId() == null) {
            showError("Der Mandant konnte nicht geöffnet werden.");
            return;
        }

        UI.getCurrent().navigate(
                TenantDetailView.class,
                new RouteParameters("tenantId", tenant.getId().toString())
        );
    }

    private void refreshGrid() {
        if (!tenantService.canViewTenants(currentUser)) {
            tenantGrid.setItems(List.of());
            return;
        }

        List<Tenant> filteredTenants = tenantService.findFilteredTenants(
                        searchField.getValue(),
                        selectedStatusFilter
                )
                .stream()
                .filter(this::matchesProjectCountFilter)
                .sorted(Comparator.comparing(
                        Tenant::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .toList();

        tenantGrid.setItems(filteredTenants);
    }

    private void openFilterDialog() {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Mandanten filtern");
        dialog.setWidth("600px");

        Span projectCountHeading = createFilterHeading("Anzahl Projekte");
        IntegerField minimumProjectCountFilter = createIntegerFilterField("Min", selectedMinimumProjectCount);
        IntegerField maximumProjectCountFilter = createIntegerFilterField("Max", selectedMaximumProjectCount);

        ComboBox<TenantStatus> statusFilter = new ComboBox<>("Status");
        statusFilter.setItems(TenantStatus.values());
        statusFilter.setItemLabelGenerator(TenantStatus::getDisplayName);
        statusFilter.setClearButtonVisible(true);
        statusFilter.setPlaceholder("Alle");
        statusFilter.setValue(selectedStatusFilter);

        FormLayout formLayout = createTwoColumnFormLayout(
                projectCountHeading,
                minimumProjectCountFilter,
                maximumProjectCountFilter,
                statusFilter
        );
        formLayout.setColspan(projectCountHeading, 2);
        formLayout.setColspan(statusFilter, 2);

        Button cancelButton = new Button("Abbrechen", event -> dialog.close());

        Button applyButton = new Button("Anwenden", event -> {
            if (!isRangeFilterValid(minimumProjectCountFilter, maximumProjectCountFilter, "Anzahl Projekte", 0, null)) {
                return;
            }

            selectedMinimumProjectCount = minimumProjectCountFilter.getValue();
            selectedMaximumProjectCount = maximumProjectCountFilter.getValue();
            selectedStatusFilter = statusFilter.getValue();

            dialog.close();
            refreshGrid();
        });
        applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        dialog.add(createDialogContent(formLayout));
        dialog.getFooter().add(cancelButton, applyButton);
        dialog.open();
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

        if (maximumValue != null && allowedMinimum != null && maximumValue < allowedMinimum) {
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

    private boolean matchesProjectCountFilter(Tenant tenant) {
        long projectCount = getDisplayedProjectCount(tenant);

        if (selectedMinimumProjectCount != null && projectCount < selectedMinimumProjectCount) {
            return false;
        }

        return selectedMaximumProjectCount == null || projectCount <= selectedMaximumProjectCount;
    }

    private void resetTenantFilters() {
        selectedMinimumProjectCount = null;
        selectedMaximumProjectCount = null;
        selectedStatusFilter = null;

        searchField.clear();
        refreshGrid();
    }

    /**
     * Öffnet den Dialog zum Anlegen oder Bearbeiten eines Mandanten.
     */
    private void openTenantDialog(Tenant tenant) {
        if (!tenantService.canManageTenants(currentUser)) {
            showError("Sie dürfen Mandanten nicht verwalten.");
            return;
        }

        boolean isNewTenant = tenant == null || tenant.getId() == null;

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(isNewTenant ? "Mandant anlegen" : "Mandant bearbeiten");

        TextField nameField = new TextField("Mandant");
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setMaxLength(150);

        ComboBox<TenantStatus> statusField = new ComboBox<>("Status");
        statusField.setItems(TenantStatus.values());
        statusField.setItemLabelGenerator(TenantStatus::getDisplayName);
        statusField.setWidthFull();
        statusField.setRequiredIndicatorVisible(true);

        TextArea notesField = new TextArea("Bemerkungen");
        notesField.setWidthFull();
        notesField.setMaxLength(2000);
        notesField.setMinHeight("100px");

        if (isNewTenant) {
            statusField.setValue(TenantStatus.AVAILABLE);
        } else {
            nameField.setValue(safe(tenant.getName()));
            statusField.setValue(tenant.getStatus() != null ? tenant.getStatus() : TenantStatus.AVAILABLE);
            notesField.setValue(safe(tenant.getNotes()));
        }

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
                String name = nameField.getValue().trim();

                if (isNewTenant) {
                    tenantService.createTenant(
                            name,
                            statusField.getValue(),
                            normalizeOptionalText(notesField.getValue()),
                            currentUser
                    );

                    showSuccess("Mandant wurde angelegt.");
                } else {
                    tenantService.updateTenant(
                            tenant.getId(),
                            name,
                            statusField.getValue(),
                            normalizeOptionalText(notesField.getValue()),
                            currentUser
                    );

                    showSuccess("Mandant wurde aktualisiert.");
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
                showSuccess("Mandant wurde gelöscht.");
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

    private Long getDisplayedProjectCount(Tenant tenant) {
        if (tenant == null || tenant.getId() == null) {
            return 0L;
        }

        return tenantService.countAllProjects(tenant.getId());
    }

    private LocalDateTime getLatestTenantDate(Tenant tenant) {
        if (tenant == null) {
            return null;
        }

        if (tenant.getUpdatedAt() != null) {
            return tenant.getUpdatedAt();
        }

        return tenant.getCreatedAt();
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

    private int getTenantStatusSortValue(TenantStatus status) {
        if (status == TenantStatus.AVAILABLE) {
            return 1;
        }

        if (status != null) {
            return 2;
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
