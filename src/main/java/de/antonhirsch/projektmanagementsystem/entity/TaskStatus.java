package de.antonhirsch.projektmanagementsystem.entity;

/**
 * Beschreibt den fachlichen Bearbeitungsstatus einer Aufgabe.
 */
public enum TaskStatus {

    OPEN("Offen"),
    IN_PROGRESS("In Bearbeitung"),
    DONE("Erledigt");

    private final String displayName;

    TaskStatus(String displayName) {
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