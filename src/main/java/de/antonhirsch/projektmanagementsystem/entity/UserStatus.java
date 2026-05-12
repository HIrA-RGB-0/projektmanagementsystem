package de.antonhirsch.projektmanagementsystem.entity;

/**
 * Beschreibt den organisatorischen Verfügbarkeitsstatus eines Benutzers.
 *
 * <p>Der Status ist fachlich von der technischen Login-Freigabe getrennt.
 * Ein Benutzer kann also organisatorisch nicht verfügbar sein, ohne dass
 * daraus automatisch eine technische Sperrung des Benutzerkontos folgt.</p>
 */
public enum UserStatus {

    AVAILABLE("Verfügbar"),
    VACATION("Urlaub"),
    SICK("Krank"),
    UNAVAILABLE("Nicht verfügbar"),
    TERMINATED("Ausgeschieden");

    private final String displayName;

    UserStatus(String displayName) {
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