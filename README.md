# Projektmanagementsystem

Webbasierte Anwendung zur Verwaltung von Projekten, Aufgaben, Benutzern und Mandanten in einem IT-Dienstleistungsunternehmen.

Das Projekt wurde im Rahmen des Moduls **„Programmierung von Web-Anwendungen“** umgesetzt. Ziel der Anwendung ist es, eine bisher tabellenbasierte Verwaltung von Projekten, Aufgaben, Projektfortschritten und Zuständigkeiten durch eine einfache, rollenbasierte Webanwendung zu ersetzen.

## Inhalt

Die Anwendung bildet zentrale Funktionen eines Projekt- und Aufgabenmanagementsystems ab:

- Anmeldung und Abmeldung von Benutzern
- Rollenbasierte Rechteverwaltung
- Benutzerverwaltung für Administratoren
- Mandantenverwaltung als Vorbereitung auf Mandantenfähigkeit
- Projektverwaltung mit Anlegen, Bearbeiten, Abschließen, Archivieren und Löschen von Projekten
- Zuordnung von Projektleitungen und Mitarbeitenden zu Projekten
- Aufgabenverwaltung innerhalb von Projekten
- Änderung des Aufgabenstatus
- Fortschrittsanzeige auf Basis erledigter Aufgaben
- Rollenabhängige Anzeige und Bearbeitung von Projekten und Aufgaben
- Persistente Speicherung der Daten in einer dateibasierten H2-Datenbank

## Rollen und Berechtigungen

Die Anwendung verwendet drei zentrale Benutzerrollen:

| Rolle | Beschreibung |
|---|---|
| `ADMIN` | Kann Benutzer, Mandanten, Projekte und Aufgaben umfassend verwalten. |
| `PROJECT_LEAD` | Kann Projekte anlegen und eigene Projekte verwalten. Projektleitungen können Aufgaben in beteiligten Projekten bearbeiten. |
| `EMPLOYEE` | Kann berechtigte Projekte und Aufgaben einsehen sowie Aufgaben in zugeordneten Projekten bearbeiten. |

Die fachlichen Berechtigungen werden in der Service-Schicht geprüft. Dadurch werden nicht nur sichtbare Schaltflächen in der Oberfläche gesteuert, sondern auch direkte Aufrufe einzelner Detailseiten abgesichert.

## Technologiestack

Verwendete Technologien:

- Java 17
- Spring Boot 3.5.13
- Vaadin 24.10.1
- Spring Security
- Spring Data JPA / Hibernate
- H2 Database
- Maven

Die Benutzeroberfläche wurde mit Vaadin serverseitig in Java umgesetzt. Ein separates JavaScript-Frontend ist daher nicht erforderlich.

## Projektstruktur

Die Anwendung ist in mehrere fachliche Schichten gegliedert:

```text
src/main/java/de/antonhirsch/projektmanagementsystem
├── config          # Initialisierung von Beispieldaten
├── entity          # JPA-Entities und Enums
├── repository      # Spring-Data-JPA-Repositories
├── security        # Login, Security-Konfiguration und CustomUserDetailsService
├── service         # Fachlogik, Berechtigungen und Datenzugriffe
└── view            # Vaadin-Views und Layouts
```

Zentrale Klassenbereiche:

| Bereich | Aufgabe |
|---|---|
| `entity` | Abbildung von Mandanten, Benutzern, Projekten und Aufgaben als Datenmodell |
| `repository` | Zugriff auf die Datenbank über Spring Data JPA |
| `service` | Fachlogik, Validierung und Berechtigungsprüfung |
| `security` | Authentifizierung, Passwortverschlüsselung und Zugriffsschutz |
| `view` | Benutzeroberfläche mit Vaadin |

## Voraussetzungen

Zum Ausführen der Anwendung werden benötigt:

- Java 17
- Internetverbindung beim ersten Start zum Laden der Maven-Abhängigkeiten
- Ein aktueller Browser
- Optional: IntelliJ IDEA oder eine andere Java-IDE

Maven muss nicht separat installiert sein, da das Projekt den Maven Wrapper enthält.

## Anwendung starten

Die Anwendung kann über den Maven Wrapper gestartet werden.

### Windows

```bash
mvnw.cmd spring-boot:run
```

Alternativ in Git Bash:

```bash
./mvnw.cmd spring-boot:run
```

### macOS / Linux

```bash
./mvnw spring-boot:run
```

Nach dem Start ist die Anwendung unter folgender Adresse erreichbar:

```text
http://localhost:8080
```

## Wichtige URLs

| Bereich | URL |
|---|---|
| Anwendung | `http://localhost:8080` |
| Login | `http://localhost:8080/login` |
| Projekte | `http://localhost:8080/projects` |
| Aufgaben | `http://localhost:8080/tasks` |
| Benutzer | `http://localhost:8080/users` |
| Mandanten | `http://localhost:8080/tenants` |
| H2-Konsole | `http://localhost:8080/h2-console` |

Die Fachseiten sind nur nach erfolgreicher Anmeldung erreichbar.

## Testdaten und Login-Daten

Beim Start der Anwendung werden über den `DataInitializer` automatisch Beispieldaten angelegt, sofern diese noch nicht vorhanden sind. Dazu gehören Mandanten, Benutzer, Projekte und Aufgaben.

Alle Testbenutzer verwenden dasselbe Standardpasswort:

```text
passwort
```

| Rolle | Benutzername | Passwort |
|---|---|---|
| `ADMIN` | `admin` | `passwort` |
| `PROJECT_LEAD` | `projektleitung` | `passwort` |
| `PROJECT_LEAD` | `projektleitung2` | `passwort` |
| `EMPLOYEE` | `mitarbeiter` | `passwort` |
| `EMPLOYEE` | `mitarbeiter2` | `passwort` |

Diese Zugänge sind ausschließlich für die lokale Demonstration und Prüfung der Anwendung vorgesehen.

## Datenbank

Die Anwendung verwendet eine dateibasierte H2-Datenbank. Dadurch bleiben gespeicherte Daten auch nach einem Neustart der Anwendung erhalten.

Konfiguration:

```text
JDBC-URL: jdbc:h2:file:./data/projektmanagementsystemdb
Benutzername: sa
Passwort: 
```

Die H2-Konsole ist erreichbar unter:

```text
http://localhost:8080/h2-console
```

Der lokale Datenbankordner `data/` wird nicht in das Git-Repository aufgenommen, da er Laufzeitdaten enthält und auf jedem System neu erzeugt werden kann.

## Tests ausführen

Die Tests können über den Maven Wrapper ausgeführt werden.

### Windows

```bash
mvnw.cmd clean test
```

Alternativ in Git Bash:

```bash
./mvnw.cmd clean test
```

### macOS / Linux

```bash
./mvnw clean test
```

Der vorhandene Spring-Boot-Test prüft, ob der Anwendungskontext inklusive Datenbankanbindung, Repositories, Services und Sicherheitskonfiguration erfolgreich geladen werden kann.

Zusätzlich wurden die zentralen Funktionen der Anwendung manuell getestet, insbesondere:

- Login und Logout
- Rollenabhängige Navigation
- Benutzerverwaltung
- Mandantenverwaltung
- Projektverwaltung
- Aufgabenverwaltung
- Statusänderungen von Aufgaben
- Fortschrittsanzeige von Projekten
- Archivieren und Abschließen von Projekten
- Sichtbarkeit und Bearbeitbarkeit abhängig von der Benutzerrolle

## Hinweise zur Persistenz

Beim ersten Start erzeugt die Anwendung die benötigten Datenbanktabellen automatisch anhand der JPA-Entities. Zusätzlich legt der `DataInitializer` Beispieldaten an.

Die Einstellung

```properties
spring.jpa.hibernate.ddl-auto=update
```

ist für die lokale Entwicklung und Demonstration geeignet. Für einen produktiven Einsatz wären kontrollierte Datenbankmigrationen, z. B. mit Flyway oder Liquibase, sinnvoller.

## Hinweise zu generierten Dateien

Vaadin kann während Entwicklung und Build automatisch Frontend-Dateien erzeugen. Diese Dateien werden nicht als fachlicher Quellcode betrachtet und müssen nicht manuell bearbeitet werden.

Typische lokale oder generierte Dateien wie

```text
target/
data/
src/main/frontend/generated/
```

werden nicht in das Repository aufgenommen.

## Abgabekontext

Dieses Projekt dient als Fallstudienprojekt für eine Webanwendung im Modul **„Programmierung von Web-Anwendungen“**.

Zur Abgabe gehören neben dem öffentlichen Code-Repository zusätzlich eine schriftliche Dokumentation mit:

- Beschreibung des Designs und der Umsetzung
- Screenshots der Benutzeroberfläche
- Beschreibung der Navigation
- Darstellung der Datenbankstruktur
- UML-Strukturdiagramm der softwaretechnischen Architektur
- Beschreibung der Qualitätssicherung und Tests
- Reflexion zum Einsatz von KI-Tools

## Weiterentwicklungsmöglichkeiten

Mögliche Erweiterungen der Anwendung wären:

- Detailliertere Mandantenisolation
- Erweiterte Aufgabenattribute wie Priorität, Fälligkeitsdatum oder Verantwortlichkeit
- Kommentarfunktion für Aufgaben
- Historie von Statusänderungen
- Exportfunktionen für Projekte und Aufgaben
- Erweiterte automatisierte Tests
- Deployment auf einem Server oder einer Cloud-Plattform