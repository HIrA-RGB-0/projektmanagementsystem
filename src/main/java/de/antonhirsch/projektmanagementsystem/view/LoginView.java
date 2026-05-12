package de.antonhirsch.projektmanagementsystem.view;

import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.FlexComponent.JustifyContentMode;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Stellt die öffentliche Login-Seite der Anwendung bereit.
 *
 * <p>Die View zeigt ein deutschsprachiges Login-Formular an, leitet bereits
 * angemeldete Benutzer zur Übersicht weiter und zeigt fehlgeschlagene
 * Anmeldeversuche über das Vaadin-LoginForm an.</p>
 */
@Route("login")
@PageTitle("Login | Projektmanagementsystem")
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver {

    private final transient AuthenticationContext authenticationContext;
    private final LoginForm loginForm = new LoginForm();

    public LoginView(AuthenticationContext authenticationContext) {
        this.authenticationContext = authenticationContext;

        configureLayout();
        configureLoginForm();

        add(createTitle(), createDescription(), loginForm);
    }

    /**
     * Reagiert auf Loginfehler und leitet bereits angemeldete Benutzer weiter.
     */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        boolean hasLoginError = event.getLocation()
                .getQueryParameters()
                .getParameters()
                .containsKey("error");

        if (hasLoginError) {
            loginForm.setError(true);
            return;
        }

        authenticationContext.getAuthenticatedUser(UserDetails.class)
                .ifPresent(userDetails -> event.forwardTo(DashboardView.class));
    }

    private void configureLayout() {
        setSizeFull();
        setJustifyContentMode(JustifyContentMode.CENTER);
        setAlignItems(Alignment.CENTER);

        getStyle().set("background-color", "var(--lumo-contrast-5pct)");
    }

    private void configureLoginForm() {
        loginForm.setI18n(createGermanLoginI18n());
        loginForm.setAction("login");
        loginForm.setForgotPasswordButtonVisible(false);

        loginForm.getElement().getStyle()
                .set("max-width", "400px")
                .set("width", "100%");
    }

    private H2 createTitle() {
        H2 title = new H2("Projektmanagementsystem");
        title.getStyle().set("margin-bottom", "0");

        return title;
    }

    private Paragraph createDescription() {
        Paragraph description = new Paragraph("Bitte melden Sie sich mit Ihren Zugangsdaten an.");
        description.getStyle()
                .set("margin-top", "0")
                .set("color", "var(--lumo-secondary-text-color)");

        return description;
    }

    private LoginI18n createGermanLoginI18n() {
        LoginI18n i18n = LoginI18n.createDefault();

        LoginI18n.Form form = i18n.getForm();
        form.setTitle("Anmeldung");
        form.setUsername("Benutzername");
        form.setPassword("Passwort");
        form.setSubmit("Anmelden");
        form.setForgotPassword("Passwort vergessen");
        i18n.setForm(form);

        LoginI18n.ErrorMessage errorMessage = i18n.getErrorMessage();
        errorMessage.setTitle("Anmeldung fehlgeschlagen");
        errorMessage.setMessage("Benutzername oder Passwort ist falsch. Bitte prüfen Sie Ihre Eingaben.");
        i18n.setErrorMessage(errorMessage);

        return i18n;
    }
}