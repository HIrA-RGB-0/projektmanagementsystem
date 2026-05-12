package de.antonhirsch.projektmanagementsystem.repository;

import de.antonhirsch.projektmanagementsystem.entity.Task;
import de.antonhirsch.projektmanagementsystem.entity.TaskStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Stellt den Datenbankzugriff auf Aufgaben bereit.
 *
 * <p>Aufgaben besitzen keine direkte Benutzerzuordnung. Sichtbarkeit und
 * Bearbeitungsrechte ergeben sich über das zugehörige Projekt.</p>
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    /**
     * Lädt eine Aufgabe mit Projekt, Mandant und Projektbeteiligten.
     */
    @Override
    @EntityGraph(attributePaths = {
            "project",
            "project.tenant",
            "project.projectLeads",
            "project.employees"
    })
    Optional<Task> findById(Long id);

    /**
     * Liefert alle Aufgaben mit den für Listenansichten und Berechtigungen benötigten Projektdaten.
     */
    @EntityGraph(attributePaths = {
            "project",
            "project.tenant",
            "project.projectLeads",
            "project.employees"
    })
    @Query("""
            select distinct t
            from Task t
            """)
    List<Task> findAllWithDetails(Sort sort);

    /**
     * Liefert alle Aufgaben eines Projekts mit den benötigten Projektdaten.
     */
    @EntityGraph(attributePaths = {
            "project",
            "project.tenant",
            "project.projectLeads",
            "project.employees"
    })
    List<Task> findByProjectId(Long projectId);

    /**
     * Liefert Aufgaben aus Projekten, in denen der angegebene Benutzer als Mitarbeitender beteiligt ist.
     */
    @EntityGraph(attributePaths = {
            "project",
            "project.tenant",
            "project.projectLeads",
            "project.employees"
    })
    @Query("""
            select distinct t
            from Task t
            join t.project p
            join p.employees e
            where e.id = :currentUserId
            """)
    List<Task> findVisibleTasksForEmployee(
            @Param("currentUserId") Long currentUserId,
            Sort sort
    );

    /**
     * Zählt alle Aufgaben eines Projekts.
     */
    long countByProjectId(Long projectId);

    /**
     * Zählt alle Aufgaben eines Projekts mit dem angegebenen Status.
     */
    long countByProjectIdAndStatus(Long projectId, TaskStatus status);
}