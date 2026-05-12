package de.antonhirsch.projektmanagementsystem.entity;

/**
 * Beschreibt den fachlichen Bearbeitungsstatus eines Projekts.
 */
public enum ProjectStatus {

    ACTIVE("Aktiv"),
    COMPLETED("Abgeschlossen"),
    ARCHIVED("Archiviert");

    private final String displayName;

    ProjectStatus(String displayName) {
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