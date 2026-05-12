package de.antonhirsch.projektmanagementsystem.repository;

import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.TenantStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Stellt den Datenbankzugriff auf Mandanten bereit.
 *
 * <p>Das Repository enthält Such- und Eindeutigkeitsabfragen. Fachliche
 * Berechtigungen und Löschregeln werden in der Service-Schicht geprüft.</p>
 */
public interface TenantRepository extends JpaRepository<Tenant, Long> {

    /**
     * Sucht einen Mandanten anhand seines Namens.
     */
    Optional<Tenant> findByName(String name);

    /**
     * Liefert Mandanten anhand optionaler Such-, Status- und Sortierkriterien.
     */
    @Query("""
            select t
            from Tenant t
            where (:status is null or t.status = :status)
              and (
                    :searchTerm is null
                    or lower(t.name) like lower(concat('%', :searchTerm, '%'))
                    or (:searchId is not null and t.id = :searchId)
              )
            """)
    List<Tenant> findFilteredTenants(
            @Param("searchTerm") String searchTerm,
            @Param("searchId") Long searchId,
            @Param("status") TenantStatus status,
            Sort sort
    );

    /**
     * Prüft, ob ein Mandantenname bereits vergeben ist.
     */
    boolean existsByName(String name);

    /**
     * Prüft, ob ein anderer Mandant denselben Namen verwendet.
     */
    boolean existsByNameAndIdNot(String name, Long tenantId);
}