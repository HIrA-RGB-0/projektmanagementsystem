package de.antonhirsch.projektmanagementsystem.entity;

/**
 * Definiert die fachlichen Benutzerrollen der Anwendung.
 *
 * <p>Die Rollen werden für die Zugriffsteuerung und für rollenabhängige
 * Funktionen innerhalb der Benutzeroberfläche verwendet.</p>
 */
public enum Role {

    ADMIN("Admin"),
    PROJECT_LEAD("Projektleitung"),
    EMPLOYEE("Mitarbeitende");

    private final String displayName;

    Role(String displayName) {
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