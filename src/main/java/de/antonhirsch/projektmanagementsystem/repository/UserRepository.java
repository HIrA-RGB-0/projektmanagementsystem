package de.antonhirsch.projektmanagementsystem.repository;

import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.entity.UserStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Stellt den Datenbankzugriff auf Benutzer bereit.
 *
 * <p>Das Repository enthält Such-, Filter-, Eindeutigkeits- und Zählabfragen.
 * Fachliche Regeln werden in der Service-Schicht umgesetzt.</p>
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Sucht einen Benutzer anhand seines Benutzernamens.
     */
    Optional<User> findByUsername(String username);

    /**
     * Liefert alle Benutzer mit der angegebenen Rolle in einer gewünschten Sortierung.
     */
    List<User> findByRole(Role role, Sort sort);

    /**
     * Liefert Benutzer anhand optionaler Such-, Rollen-, Status- und Sortierkriterien.
     */
    @Query("""
            select u
            from User u
            where (:role is null or u.role = :role)
              and (:status is null or u.status = :status)
              and (
                    :searchTerm is null
                    or lower(u.username) like lower(concat('%', :searchTerm, '%'))
                    or (:searchId is not null and u.id = :searchId)
              )
            """)
    List<User> findFilteredUsers(
            @Param("searchTerm") String searchTerm,
            @Param("searchId") Long searchId,
            @Param("role") Role role,
            @Param("status") UserStatus status,
            Sort sort
    );

    /**
     * Prüft, ob ein Benutzername bereits vergeben ist.
     */
    boolean existsByUsername(String username);

    /**
     * Prüft, ob ein anderer Benutzer denselben Benutzernamen verwendet.
     */
    boolean existsByUsernameAndIdNot(String username, Long userId);

    /**
     * Zählt Benutzer mit der angegebenen Rolle.
     */
    long countByRole(Role role);
}