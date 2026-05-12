package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Definiert das gemeinsame Grundlayout für die geschützten Ansichten der Anwendung.
 *
 * <p>Das Layout stellt die Kopfzeile mit angemeldetem Benutzer, Abmeldefunktion
 * und die seitliche Hauptnavigation bereit. Die eigentlichen Inhalte werden von
 * den jeweiligen Views innerhalb dieses Layouts angezeigt.</p>
 */
@PermitAll
public class MainLayout extends AppLayout {

    private final transient AuthenticationContext authenticationContext;

    public MainLayout(AuthenticationContext authenticationContext) {
        this.authenticationContext = authenticationContext;

        setPrimarySection(Section.DRAWER);

        addToNavbar(createHeader());
        addToDrawer(createNavigation());
    }

    private HorizontalLayout createHeader() {
        DrawerToggle drawerToggle = new DrawerToggle();

        H1 title = new H1("Projektmanagementsystem");
        title.getStyle()
                .set("font-size", "var(--lumo-font-size-l)")
                .set("margin", "0");

        Span userInfo = new Span(loadCurrentUsername());
        userInfo.getStyle()
                .set("color", "var(--lumo-secondary-text-color)")
                .set("font-size", "var(--lumo-font-size-s)");

        Button logoutButton = new Button("Abmelden", event -> authenticationContext.logout());
        logoutButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        HorizontalLayout header = new HorizontalLayout(drawerToggle, title, userInfo, logoutButton);
        header.setWidthFull();
        header.setPadding(true);
        header.setSpacing(true);
        header.setAlignItems(FlexComponent.Alignment.CENTER);

        header.expand(title);

        return header;
    }

    private SideNav createNavigation() {
        SideNav navigation = new SideNav();

        navigation.addItem(new SideNavItem(
                "Übersicht",
                DashboardView.class,
                VaadinIcon.DASHBOARD.create()
        ));

        navigation.addItem(new SideNavItem(
                "Projekte",
                ProjectView.class,
                VaadinIcon.FOLDER_OPEN.create()
        ));

        navigation.addItem(new SideNavItem(
                "Aufgaben",
                TaskView.class,
                VaadinIcon.TASKS.create()
        ));

        navigation.addItem(new SideNavItem(
                "Benutzer",
                UserView.class,
                VaadinIcon.USERS.create()
        ));

        navigation.addItem(new SideNavItem(
                "Mandanten",
                TenantView.class,
                VaadinIcon.BUILDING.create()
        ));

        return navigation;
    }

    private String loadCurrentUsername() {
        return authenticationContext
                .getAuthenticatedUser(UserDetails.class)
                .map(UserDetails::getUsername)
                .orElse("Benutzer");
    }
}