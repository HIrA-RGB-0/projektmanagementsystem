package de.antonhirsch.projektmanagementsystem.repository;

import de.antonhirsch.projektmanagementsystem.entity.Project;
import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Stellt den Datenbankzugriff auf Projekte bereit.
 *
 * <p>Zusätzlich zu einfachen CRUD-Operationen enthält das Repository
 * projektbezogene Filter-, Eindeutigkeits- und Zählabfragen. Die endgültige
 * Sichtbarkeitsprüfung erfolgt bewusst in der Service-Schicht.</p>
 */
public interface ProjectRepository extends JpaRepository<Project, Long> {

    /**
     * Lädt ein Projekt mit den Beziehungen, die für Detailansichten
     * und Berechtigungsprüfungen benötigt werden.
     */
    @Override
    @EntityGraph(attributePaths = {"tenant", "projectLeads", "employees"})
    Optional<Project> findById(Long id);

    /**
     * Liefert Projekte anhand optionaler Filterkriterien.
     */
    @EntityGraph(attributePaths = {"tenant", "projectLeads", "employees"})
    @Query("""
            select distinct p
            from Project p
            where (:status is null or p.status = :status)
              and (:tenantId is null or p.tenant.id = :tenantId)
              and (
                    :projectLeadId is null
                    or exists (
                        select leadProject.id
                        from Project leadProject
                        join leadProject.projectLeads projectLead
                        where leadProject.id = p.id
                          and projectLead.id = :projectLeadId
                    )
              )
              and (
                    :employeeId is null
                    or exists (
                        select employeeProject.id
                        from Project employeeProject
                        join employeeProject.employees employee
                        where employeeProject.id = p.id
                          and employee.id = :employeeId
                    )
              )
            """)
    List<Project> findFilteredProjects(
            @Param("status") ProjectStatus status,
            @Param("tenantId") Long tenantId,
            @Param("projectLeadId") Long projectLeadId,
            @Param("employeeId") Long employeeId,
            Sort sort
    );

    /**
     * Prüft, ob innerhalb eines Mandanten bereits ein Projekt mit diesem Namen existiert.
     */
    boolean existsByTenantIdAndName(Long tenantId, String name);

    /**
     * Prüft, ob ein anderer Projektdatensatz innerhalb desselben Mandanten denselben Namen verwendet.
     */
    boolean existsByTenantIdAndNameAndIdNot(Long tenantId, String name, Long projectId);

    /**
     * Prüft, ob ein Benutzer noch als Projektleitung oder Mitarbeitender beteiligt ist.
     */
    boolean existsByProjectLeads_IdOrEmployees_Id(Long projectLeadId, Long employeeId);

    /**
     * Prüft, ob einem Mandanten noch Projekte zugeordnet sind.
     */
    boolean existsByTenantId(Long tenantId);

    /**
     * Zählt alle Projekte eines Mandanten.
     */
    long countByTenantId(Long tenantId);

    /**
     * Zählt alle Projekte eines Mandanten mit dem angegebenen Status.
     */
    long countByTenantIdAndStatus(Long tenantId, ProjectStatus status);
}