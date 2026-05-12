package de.antonhirsch.projektmanagementsystem.entity;

/**
 * Beschreibt die fachliche Verfügbarkeit eines Mandanten.
 */
public enum TenantStatus {

    AVAILABLE("Verfügbar"),
    UNAVAILABLE("Nicht verfügbar");

    private final String displayName;

    TenantStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}