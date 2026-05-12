package de.antonhirsch.projektmanagementsystem.service;

import de.antonhirsch.projektmanagementsystem.entity.ProjectStatus;
import de.antonhirsch.projektmanagementsystem.entity.Role;
import de.antonhirsch.projektmanagementsystem.entity.Tenant;
import de.antonhirsch.projektmanagementsystem.entity.TenantStatus;
import de.antonhirsch.projektmanagementsystem.entity.User;
import de.antonhirsch.projektmanagementsystem.repository.ProjectRepository;
import de.antonhirsch.projektmanagementsystem.repository.TenantRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Bündelt die fachliche Verwaltung von Mandanten.
 *
 * <p>Mandanten dienen als organisatorische Trennung für Projekte. Der Service
 * kapselt das Laden, Erstellen, Bearbeiten und Löschen von Mandanten sowie
 * mandantenbezogene Auswertungen zu zugeordneten Projekten.</p>
 */
@Service
@Transactional(readOnly = true)
public class TenantService {

    private static final Sort DEFAULT_TENANT_SORT =
            Sort.by(Sort.Direction.ASC, "name");

    private final TenantRepository tenantRepository;
    private final ProjectRepository projectRepository;

    public TenantService(
            TenantRepository tenantRepository,
            ProjectRepository projectRepository
    ) {
        this.tenantRepository = tenantRepository;
        this.projectRepository = projectRepository;
    }

    public List<Tenant> findAll() {
        return tenantRepository.findAll(DEFAULT_TENANT_SORT);
    }

    public List<Tenant> findFilteredTenants(String searchTerm, TenantStatus status) {
        String normalizedSearchTerm = normalizeOptionalSearchTerm(searchTerm);
        Long searchId = parseSearchId(normalizedSearchTerm);

        return tenantRepository.findFilteredTenants(
                normalizedSearchTerm,
                searchId,
                status,
                DEFAULT_TENANT_SORT
        );
    }

    public Optional<Tenant> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }

        return tenantRepository.findById(id);
    }

    public Optional<Tenant> findByName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }

        return tenantRepository.findByName(name.trim());
    }

    /**
     * Erstellt einen neuen Mandanten.
     *
     * <p>Mandanten dürfen nur von Admins verwaltet werden.</p>
     */
    @Transactional
    public Tenant createTenant(
            String name,
            TenantStatus status,
            String notes,
            User currentUser
    ) {
        validateCanManageTenants(currentUser);

        Tenant tenant = new Tenant();
        tenant.setName(name);
        tenant.setStatus(status);
        tenant.setNotes(notes);

        return save(tenant);
    }

    /**
     * Aktualisiert einen bestehenden Mandanten.
     *
     * <p>Mandanten dürfen nur von Admins verwaltet werden.</p>
     */
    @Transactional
    public Tenant updateTenant(
            Long tenantId,
            String name,
            TenantStatus status,
            String notes,
            User currentUser
    ) {
        validateCanManageTenants(currentUser);

        Tenant tenant = getExistingTenant(tenantId);
        tenant.setName(name);
        tenant.setStatus(status);
        tenant.setNotes(notes);

        return save(tenant);
    }

    /**
     * Speichert einen Mandanten mit fachlicher Validierung, aber ohne eigene Benutzerprüfung.
     */
    @Transactional
    public Tenant save(Tenant tenant) {
        validateTenant(tenant);
        applyTenantDefaults(tenant);

        String normalizedName = validateAndNormalizeTenantName(tenant.getName());

        if (tenant.getId() == null) {
            validateUniqueTenantNameForCreate(normalizedName);
        } else {
            validateUniqueTenantNameForUpdate(normalizedName, tenant.getId());
        }

        tenant.setName(normalizedName);
        tenant.setNotes(normalizeOptionalText(tenant.getNotes()));

        return tenantRepository.save(tenant);
    }

    /**
     * Löscht einen Mandanten nur, wenn keine Projekte mehr zugeordnet sind.
     */
    @Transactional
    public void deleteTenant(Long tenantId, User currentUser) {
        validateCanManageTenants(currentUser);

        Tenant tenant = getExistingTenant(tenantId);
        validateTenantHasNoProjects(tenant);

        tenantRepository.delete(tenant);
    }

    public long countAllProjects(Long tenantId) {
        if (tenantId == null) {
            return 0;
        }

        return projectRepository.countByTenantId(tenantId);
    }

    public long countActiveProjects(Long tenantId) {
        return countProjectsByStatus(tenantId, ProjectStatus.ACTIVE);
    }

    public long countCompletedProjects(Long tenantId) {
        return countProjectsByStatus(tenantId, ProjectStatus.COMPLETED);
    }

    public long countArchivedProjects(Long tenantId) {
        return countProjectsByStatus(tenantId, ProjectStatus.ARCHIVED);
    }

    public boolean canViewTenants(User user) {
        return hasValidUser(user);
    }

    public boolean canManageTenants(User user) {
        return hasValidUser(user) && user.getRole() == Role.ADMIN;
    }

    private Tenant getExistingTenant(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Die Mandanten-ID darf nicht null sein.");
        }

        return tenantRepository.findById(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Der Mandant wurde nicht gefunden."));
    }

    private long countProjectsByStatus(Long tenantId, ProjectStatus status) {
        if (tenantId == null || status == null) {
            return 0;
        }

        return projectRepository.countByTenantIdAndStatus(tenantId, status);
    }

    private void validateTenant(Tenant tenant) {
        if (tenant == null) {
            throw new IllegalArgumentException("Der Mandant darf nicht null sein.");
        }

        validateAndNormalizeTenantName(tenant.getName());
    }

    private void applyTenantDefaults(Tenant tenant) {
        if (tenant.getStatus() == null) {
            tenant.setStatus(TenantStatus.AVAILABLE);
        }
    }

    private String validateAndNormalizeTenantName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Der Mandantenname darf nicht leer sein.");
        }

        return name.trim();
    }

    private void validateUniqueTenantNameForCreate(String name) {
        if (tenantRepository.existsByName(name)) {
            throw new IllegalArgumentException("Es existiert bereits ein Mandant mit diesem Namen.");
        }
    }

    private void validateUniqueTenantNameForUpdate(String name, Long tenantId) {
        if (tenantRepository.existsByNameAndIdNot(name, tenantId)) {
            throw new IllegalArgumentException("Es existiert bereits ein anderer Mandant mit diesem Namen.");
        }
    }

    private void validateCanManageTenants(User currentUser) {
        if (!canManageTenants(currentUser)) {
            throw new IllegalArgumentException("Diese Aktion darf nur von einem Admin ausgeführt werden.");
        }
    }

    private void validateTenantHasNoProjects(Tenant tenant) {
        if (tenant.getId() != null && projectRepository.existsByTenantId(tenant.getId())) {
            throw new IllegalArgumentException(
                    "Dieser Mandant besitzt noch Projekte und kann daher nicht gelöscht werden. "
                            + "Setze den Status stattdessen auf „Nicht verfügbar“."
            );
        }
    }

    private String normalizeOptionalSearchTerm(String searchTerm) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return null;
        }

        return searchTerm.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private Long parseSearchId(String searchTerm) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return null;
        }

        try {
            return Long.parseLong(searchTerm);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean hasValidUser(User user) {
        return user != null && user.getId() != null && user.getRole() != null;
    }
}