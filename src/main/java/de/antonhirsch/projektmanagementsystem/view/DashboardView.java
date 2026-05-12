package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Stellt die geschützte Startseite nach erfolgreicher Anmeldung dar.
 *
 * <p>Die View gibt einen Überblick über die zentralen Funktionsbereiche der
 * Anwendung und bietet direkte Navigation zu Projekt-, Aufgaben-, Benutzer-
 * und Mandantenverwaltung.</p>
 */
@Route(value = "", layout = MainLayout.class)
@PageTitle("Übersicht | Projektmanagementsystem")
@PermitAll
public class DashboardView extends VerticalLayout {

    private static final String PAGE_MAX_WIDTH = "1100px";

    private final transient AuthenticationContext authenticationContext;

    public DashboardView(AuthenticationContext authenticationContext) {
        this.authenticationContext = authenticationContext;

        configureLayout();
        add(createPageContent());
    }

    private void configureLayout() {
        setSizeFull();
        setPadding(true);
        setSpacing(false);
        setAlignItems(FlexComponent.Alignment.CENTER);

        getStyle()
                .set("min-width", "0")
                .set("overflow-x", "hidden");
    }

    private VerticalLayout createPageContent() {
        VerticalLayout content = new VerticalLayout(
                createWelcomeCard(),
                createNavigationOverview()
        );

        content.setWidthFull();
        content.setMaxWidth(PAGE_MAX_WIDTH);
        content.setPadding(false);
        content.setSpacing(true);

        content.getStyle()
                .set("margin", "0 auto")
                .set("box-sizing", "border-box")
                .set("min-width", "0");

        return content;
    }

    private VerticalLayout createWelcomeCard() {
        H2 title = new H2("Übersicht");
        title.getStyle().set("margin", "0");

        Paragraph welcomeText = new Paragraph("Willkommen zurück, " + loadCurrentUsername() + ".");
        welcomeText.getStyle()
                .set("margin", "0")
                .set("font-size", "var(--lumo-font-size-l)")
                .set("font-weight", "600");

        Paragraph descriptionText = new Paragraph(
                "Das Projektmanagementsystem unterstützt eine rollenbasierte Verwaltung von Projekten, "
                        + "Aufgaben, Benutzern und Mandanten. Die sichtbaren Inhalte richten sich nach "
                        + "den Berechtigungen des angemeldeten Benutzers."
        );
        descriptionText.getStyle()
                .set("margin", "0")
                .set("color", "var(--lumo-secondary-text-color)")
                .set("line-height", "1.5");

        VerticalLayout card = new VerticalLayout(title, welcomeText, descriptionText);
        card.setWidthFull();
        card.setPadding(true);
        card.setSpacing(true);
        applyCardStyle(card);

        return card;
    }

    private VerticalLayout createNavigationOverview() {
        H3 sectionTitle = new H3("Funktionsbereiche");
        sectionTitle.getStyle()
                .set("margin-top", "0")
                .set("margin-bottom", "0");

        Paragraph sectionDescription = new Paragraph(
                "Die Anwendung gliedert die zentralen Anforderungen der Fallstudie in klar getrennte Verwaltungsbereiche."
        );
        sectionDescription.getStyle()
                .set("margin", "0")
                .set("color", "var(--lumo-secondary-text-color)");

        HorizontalLayout cardGrid = new HorizontalLayout(
                createNavigationCard(
                        "Projektverwaltung",
                        "Projekte bilden den fachlichen Rahmen der Arbeit. Sie können angelegt, bearbeitet, "
                                + "abgeschlossen oder archiviert werden. Zusätzlich lassen sich Projektleitungen "
                                + "und Mitarbeitende zuordnen sowie der Fortschritt anhand erledigter Aufgaben nachvollziehen.",
                        VaadinIcon.FOLDER_OPEN,
                        ProjectView.class
                ),
                createNavigationCard(
                        "Aufgabenverwaltung",
                        "Aufgaben machen die Projektarbeit konkret. Innerhalb berechtigter Projekte können "
                                + "Arbeitspakete erstellt, bearbeitet und über die Statuswerte Offen, In Bearbeitung "
                                + "und Erledigt gesteuert werden.",
                        VaadinIcon.TASKS,
                        TaskView.class
                ),
                createNavigationCard(
                        "Benutzerverwaltung",
                        "Benutzerkonten und Rollen steuern den Zugriff auf die Anwendung. Hier werden fachliche "
                                + "Zuständigkeiten, Loginmöglichkeiten und Berechtigungen nachvollziehbar verwaltet.",
                        VaadinIcon.USERS,
                        UserView.class
                ),
                createNavigationCard(
                        "Mandantenverwaltung",
                        "Mandanten strukturieren die Anwendung organisatorisch. Zugeordnete Projekte können getrennt "
                                + "betrachtet werden, sodass die Projektverwaltung auch über mehrere Bereiche hinweg übersichtlich bleibt.",
                        VaadinIcon.BUILDING,
                        TenantView.class
                )
        );

        cardGrid.setWidthFull();
        cardGrid.setPadding(false);
        cardGrid.setSpacing(true);

        cardGrid.getStyle()
                .set("flex-wrap", "wrap")
                .set("gap", "var(--lumo-space-m)")
                .set("min-width", "0");

        VerticalLayout section = new VerticalLayout(sectionTitle, sectionDescription, cardGrid);
        section.setWidthFull();
        section.setPadding(false);
        section.setSpacing(true);

        return section;
    }

    private VerticalLayout createNavigationCard(
            String title,
            String description,
            VaadinIcon iconType,
            Class<? extends Component> navigationTarget
    ) {
        Icon icon = iconType.create();
        icon.setSize("28px");
        icon.getStyle().set("color", "var(--lumo-primary-color)");

        Span titleSpan = new Span(title);
        titleSpan.getStyle()
                .set("font-weight", "700")
                .set("font-size", "var(--lumo-font-size-m)");

        Paragraph descriptionText = new Paragraph(description);
        descriptionText.getStyle()
                .set("margin", "0")
                .set("color", "var(--lumo-secondary-text-color)")
                .set("line-height", "1.5");

        Button openButton = new Button("Öffnen", event -> UI.getCurrent().navigate(navigationTarget));
        openButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        HorizontalLayout titleRow = new HorizontalLayout(icon, titleSpan);
        titleRow.setWidthFull();
        titleRow.setPadding(false);
        titleRow.setSpacing(true);
        titleRow.setAlignItems(FlexComponent.Alignment.CENTER);

        VerticalLayout card = new VerticalLayout(titleRow, descriptionText, openButton);
        card.setPadding(true);
        card.setSpacing(true);

        card.getStyle()
                .set("flex", "1 1 240px")
                .set("min-width", "240px");

        applyCardStyle(card);

        return card;
    }

    private void applyCardStyle(Component component) {
        component.getElement().getStyle()
                .set("box-sizing", "border-box")
                .set("border", "1px solid var(--lumo-contrast-10pct)")
                .set("border-radius", "var(--lumo-border-radius-l)")
                .set("background", "var(--lumo-base-color)");
    }

    private String loadCurrentUsername() {
        return authenticationContext
                .getAuthenticatedUser(UserDetails.class)
                .map(UserDetails::getUsername)
                .orElse("Benutzer");
    }
}