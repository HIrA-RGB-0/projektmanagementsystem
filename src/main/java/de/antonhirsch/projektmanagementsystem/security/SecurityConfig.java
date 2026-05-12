package de.antonhirsch.projektmanagementsystem.security;

import com.vaadin.flow.spring.security.VaadinSecurityConfigurer;
import de.antonhirsch.projektmanagementsystem.view.LoginView;
import org.springframework.boot.autoconfigure.security.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Konfiguriert die Authentifizierung und Zugriffssicherung der Vaadin-Anwendung.
 *
 * <p>Die Konfiguration bindet Vaadin in Spring Security ein, registriert die
 * Login-Ansicht und stellt den Passwort-Encoder für gespeicherte Benutzerpasswörter
 * bereit. Zusätzlich wird die H2-Konsole für die lokale Entwicklung freigegeben.</p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Erstellt die zentrale SecurityFilterChain der Anwendung.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        configureH2ConsoleAccess(http);
        configureVaadinSecurity(http);

        return http.build();
    }

    /**
     * Stellt den Passwort-Encoder für Benutzerpasswörter bereit.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Erlaubt den Zugriff auf die H2-Konsole für lokale Entwicklungszwecke.
     */
    private void configureH2ConsoleAccess(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(PathRequest.toH2Console()).permitAll()
        );

        http.csrf(csrf -> csrf
                .ignoringRequestMatchers(PathRequest.toH2Console())
        );

        http.headers(headers -> headers
                .frameOptions(frameOptions -> frameOptions.sameOrigin())
        );
    }

    /**
     * Bindet Vaadin in Spring Security ein und registriert die LoginView.
     */
    private void configureVaadinSecurity(HttpSecurity http) throws Exception {
        http.with(VaadinSecurityConfigurer.vaadin(), configurer ->
                configurer.loginView(LoginView.class)
        );
    }
}