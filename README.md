# DailyKit

An offline personal organizer for Android 8.0 and up. English interface, local storage, no account, ads or internet permission.

[Download the latest preview APK](https://github.com/MengWoods/DailyKit/releases/download/preview/DailyKit.apk) · [Build history](https://github.com/MengWoods/DailyKit/actions/workflows/android.yml)

## Everyday use

- **Notes** saves edits automatically. Pin important notes, choose a background or search titles and text.
- **Calendar** opens on a Monday–Sunday week. The default **Fit to screen** view shows all 24 hours, with 88% of the height reserved for 06:00–22:00. Choose **Settings → Week layout → Scrollable** for equal-height hours. Swipe horizontally to change weeks, tap a date for its agenda, or choose **4 weeks** for 28 consecutive days. Tap a time slot to set a start time, or use **+** for an all-day event. Tap a block to change the title, date, time, notes, color or reminder. Timed events start and end on the same day. Optional Android background reminders can arrive late. All-day reminders target 09:00. Times use the device time zone at scheduling.
- **Lists** keeps shopping and tasks separate. Open a list and tap the pencil to pin it or change its background. Tap the keyboard action to enter consecutive items. Hold the handle and drop on another row in the same completion group. Reset keeps every item. Clear done removes checked items.
- **Settings** offers system, light and dark themes. Export a private JSON backup before changing devices, uninstalling or testing an upgrade. Import replaces all records after confirmation.

## Build and test

Use JDK 17, Android SDK 35 and Build Tools 34.0.0. Set ANDROID_HOME and run:

```sh
./gradlew testDebugUnitTest assembleDebug
```

Find the APK under `app/build/outputs/apk/debug/`. Every push builds a downloadable Actions artifact. Successful main builds also update the preview release. Preview builds are debuggable and intended for testing.

For consistent preview updates, configure the repository secret DAILYKIT_TEST_KEY with a base64-encoded Android debug keystore (standard debug alias and passwords). Set DAILYKIT_KEY locally to the absolute path of the matching file. Without a secret, hosted runners use temporary signatures. Never use a production key for previews.

[Privacy](PRIVACY.md) · [Contributing](CONTRIBUTING.md) · [MIT license](LICENSE)
