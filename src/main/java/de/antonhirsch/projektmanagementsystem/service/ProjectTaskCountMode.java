package de.antonhirsch.projektmanagementsystem.service;

/**
 * Definiert die verfügbaren Zählweisen für Aufgaben in der Projektübersicht.
 */
public enum ProjectTaskCountMode {

    TOTAL("Aufgaben gesamt"),
    IN_PROGRESS("Aufgaben in Bearbeitung"),
    DONE("Aufgaben abgeschlossen");

    private final String displayName;

    ProjectTaskCountMode(String displayName) {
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