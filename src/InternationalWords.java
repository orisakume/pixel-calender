package app.pixelcalender;
import java.util.*;
final class InternationalWords {
    private static final Map<String, String[]> WORDS = new HashMap<>();
    static {
        WORDS.put("Today", new String[]{"Heute", "Hoy"});
        WORDS.put("Day", new String[]{"Tag", "Día"});
        WORDS.put("Week", new String[]{"Woche", "Semana"});
        WORDS.put("Month", new String[]{"Monat", "Mes"});
        WORDS.put("Year", new String[]{"Jahr", "Año"});
        WORDS.put("Search", new String[]{"Suchen", "Buscar"});
        WORDS.put("Upcoming", new String[]{"Anstehend", "Próximos"});
        WORDS.put("Tasks", new String[]{"Aufgaben", "Tareas"});
        WORDS.put("Settings", new String[]{"Einstellungen", "Ajustes"});
        WORDS.put("Add event", new String[]{"Termin hinzufügen", "Añadir evento"});
        WORDS.put("New event", new String[]{"Neuer Termin", "Nuevo evento"});
        WORDS.put("Edit event", new String[]{"Termin bearbeiten", "Editar evento"});
        WORDS.put("Agenda", new String[]{"Terminübersicht", "Agenda"});
        WORDS.put("Nothing scheduled", new String[]{"Keine Termine", "No hay eventos"});
        WORDS.put("Language", new String[]{"Sprache", "Idioma"});
        WORDS.put("Location", new String[]{"Region", "Región"});
        WORDS.put("Save", new String[]{"Speichern", "Guardar"});
        WORDS.put("Cancel", new String[]{"Abbrechen", "Cancelar"});
        WORDS.put("Delete", new String[]{"Löschen", "Eliminar"});
        WORDS.put("Back", new String[]{"Zurück", "Atrás"});
        WORDS.put("Next", new String[]{"Weiter", "Siguiente"});
        WORDS.put("Previous", new String[]{"Zurück", "Anterior"});
        WORDS.put("Birthday", new String[]{"Geburtstag", "Cumpleaños"});
        WORDS.put("Birthdays", new String[]{"Geburtstage", "Cumpleaños"});
        WORDS.put("Public holidays", new String[]{"Gesetzliche Feiertage", "Días festivos"});
        WORDS.put("Festivals", new String[]{"Feste", "Festivales"});
        WORDS.put("Moon phases", new String[]{"Mondphasen", "Fases lunares"});
        WORDS.put("Calendar visibility", new String[]{"Kalenderanzeige", "Visibilidad del calendario"});
        WORDS.put("Holiday", new String[]{"Feiertag", "Festivo"});
        WORDS.put("Festival", new String[]{"Fest", "Festival"});
        WORDS.put("Weather", new String[]{"Wetter", "Tiempo"});
        WORDS.put("Countdown", new String[]{"Countdown", "Cuenta atrás"});
        WORDS.put("Pin countdown", new String[]{"Countdown anheften", "Fijar cuenta atrás"});
        WORDS.put("Widget background", new String[]{"Widget-Hintergrund", "Fondo del widget"});
        WORDS.put("Choose photo", new String[]{"Foto auswählen", "Elegir foto"});
        WORDS.put("All day", new String[]{"Ganztägig", "Todo el día"});
        WORDS.put("Repeat", new String[]{"Wiederholen", "Repetir"});
        WORDS.put("Title", new String[]{"Titel", "Título"});
        WORDS.put("Notes", new String[]{"Notizen", "Notas"});
        WORDS.put("New task", new String[]{"Neue Aufgabe", "Nueva tarea"});
        WORDS.put("Deadline", new String[]{"Frist", "Fecha límite"});
        WORDS.put("On", new String[]{"An", "Activado"});
        WORDS.put("Off", new String[]{"Aus", "Desactivado"});
        WORDS.put("Continue", new String[]{"Weiter", "Continuar"});
        WORDS.put("Choose your location", new String[]{"Region auswählen", "Elige tu región"});
        WORDS.put("Choose a calendar to see local holidays and festivals.", new String[]{"Wähle einen Kalender für lokale Feiertage und Feste.", "Elige un calendario para ver los festivos locales."});
        WORDS.put("Reminder", new String[]{"Erinnerung", "Recordatorio"});
        WORDS.put("Full moon", new String[]{"Vollmond", "Luna llena"});
        WORDS.put("New moon", new String[]{"Neumond", "Luna nueva"});
        WORDS.put("Christmas", new String[]{"Weihnachten", "Navidad"});
    }
    static String get(int index, String key) {
        String[] words = WORDS.get(key);
        return words == null || index >= words.length ? key : words[index];
    }
}