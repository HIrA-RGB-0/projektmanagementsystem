package de.antonhirsch.projektmanagementsystem.security;

import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lädt Benutzerkonten aus der Datenbank für die Authentifizierung mit Spring Security.
 *
 * <p>Die Klasse bildet die eigene Benutzer-Entität auf das von Spring Security
 * erwartete UserDetails-Modell ab. Dadurch können gespeicherte Passworthashes,
 * Rollen und Login-Freigaben für die Anmeldung verwendet werden.</p>
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Lädt einen Benutzer anhand seines Benutzernamens und erstellt daraus ein UserDetails-Objekt.
     */
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizedUsername = normalizeUsername(username);

        User user = userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Der Benutzer wurde nicht gefunden."));

        validateUserForLogin(user);

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPassword())
                .roles(user.getRole().name())
                .disabled(!user.isLoginAllowed())
                .build();
    }

    private String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("Es wurde kein Benutzername angegeben.");
        }

        return username.trim();
    }

    private void validateUserForLogin(User user) {
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new UsernameNotFoundException("Für diesen Benutzer ist kein gültiges Passwort hinterlegt.");
        }

        if (user.getRole() == null) {
            throw new UsernameNotFoundException("Für diesen Benutzer ist keine gültige Rolle hinterlegt.");
        }

        if (user.getStatus() == null) {
            throw new UsernameNotFoundException("Für diesen Benutzer ist kein gültiger Status hinterlegt.");
        }
    }
}