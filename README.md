# Pixel Calender

Pixel Calender is an offline-first Android calendar with a liquid-glass interface. Browse your schedule by day, week, month, or year, and see local holidays and festival themes for the region you choose.

[Download the latest Android APK](https://github.com/orisakume/pixel-calender/releases/latest)

## Screenshots

<table>
  <tr>
    <th>Month view</th>
    <th>Reminder alerts</th>
    <th>Diwali theme preview</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/month-view.png" alt="Pixel Calender month view with a selected date" width="240"></td>
    <td><img src="docs/screenshots/reminder-alerts.png" alt="Multiple reminder times in the event editor" width="240"></td>
    <td><img src="docs/screenshots/diwali-theme.png" alt="Diwali theme with a warm amber background and glass controls" width="240"></td>
  </tr>
</table>

## Features

- **Calendar views** for day, week, month, and year. Swipe across the month grid to change months, or tap the calendar header to jump to a year.
- **Offline search and agenda** for events, birthdays, and holidays, with an upcoming 30-day view.
- **Timed, overnight, multi-day, and all-day events** with notes, locations, and meeting links. Day and Week views show timed blocks. The app uses a 12-hour clock.
- **Flexible recurring events** with weekday and alternate-week schedules, an optional end date, and controls to edit or delete one occurrence, future occurrences, or the whole series.
- **Color-coded calendars** with separate Personal, Work, and Family visibility controls.
- **Calendar files** with iCalendar (.ics) import and export and local backup and restore for events and settings.
- **Multiple reminders** at the selected time or up to a week ahead. Notifications offer **Snooze 10 min** and **Done**. Done silences the remaining alerts for that occurrence.
- **Yearly birthdays** added manually or displayed from Android Contacts with permission. Tap a contact birthday to create a yearly entry with your own alerts.
- **Regional holidays and festival themes** across 15 location choices. Choose a location during setup or in Settings. The app applies selected festival palettes automatically on their dates.
- **Optional Google Calendar integration** for reading visible calendars and saving events and guest lists to writable calendars through Android Calendar Provider.
- **Home-screen widgets** for today's agenda and a resizable liquid-glass month grid that defaults to medium (4 × 3) and opens the tapped date.
- **Six interface languages** including English, Hindi, Malayalam, Tamil, French, and Japanese.

### Regional coverage

Choose from India, Kerala, Tamil Nadu, Delhi, Maharashtra, Odisha, Assam, West Bengal, the United States, the United Kingdom (England and Wales), Canada, Australia, Singapore, Japan, and Hong Kong. The bundled calendar includes a selected set of holidays and festivals for each location, with most movable dates covered for 2026–2027. Add secondary locations under Holiday calendars. England and Wales and Hong Kong can receive newer dates from their official feeds.

## Permissions and data

Location is selected manually. Events and settings are stored on the device. Notification permission enables reminder alerts. Calendar and Contacts access are optional and support the linked Google Calendar and birthday features.

## Install or build

The release APK is a test-signed build for Android 8.0 or later. Download it from Releases and open it on your phone to install.

To build on Windows, use PowerShell 7, Android SDK Platform 36, Android SDK Build-Tools 36.0.0, and a JDK. The build script uses the default Android Studio and SDK paths or the `JAVA_HOME` and `ANDROID_HOME` environment variables.

```powershell
pwsh -NoProfile -File .\build.ps1
```

The APK is generated at `build\Pixel-Calender.apk`.

## License

Pixel Calender is licensed under the [Apache License 2.0](LICENSE).
