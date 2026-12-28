# Medication Alarm

A simple Android alarm for taking medicine on time. You enter when you took the first dose and how often to take it; every later alarm is worked out from that.

Works on Android 8 and newer. Everything stays on the phone. The internet is used only to look for a new version when you tap **Check** in Settings.

## Adding a feature safely

1. Make a branch and change the code.
2. Push it. GitHub runs every test, including the real app on two virtual phones.
3. When everything is green, raise the number in `version.properties` and merge to `main`.
4. GitHub builds, signs and publishes the new version. Phones install it over the old one and keep all data.

| Where | What |
| --- | --- |
| `domain/` | The rules: dose times, missed doses, snooze, saved-data format. Plain Kotlin, no Android. |
| `alarm/` | Setting alarms, ringing, the notification, restarts. |
| `data/` | The saved file and the update check. |
| `ui/` | The screens. A new page is one line in `Tab` plus its drawing in `MainActivity`. |

Rules that keep updates from breaking things:

- Change data only through `App.change`. It saves, then sets the next alarm again.
- A new saved field needs a default value. If a field is renamed or changes meaning, raise `DATA_VERSION`, add a step to `Codec.migrations`, and keep `backup-v1.json` and its test.
- Never lose the signing key. Android refuses an update signed with a different one.

## Publishing (set up once)

In the repo, open **Settings > Secrets and variables > Actions** and add:

- `SIGNING_KEY`: the text of the signing key file
- `SIGNING_PASSWORD`: its password

The key itself must never be committed.

## Good to know

- **Show over other apps** is used for one thing: opening the full-screen alarm while another app is in use. Without it, Android shows a pop-up instead.
- Saved data is kept in storage that can be read after a restart before the phone is unlocked. That is what lets an alarm ring then.
- An unanswered dose rings again for up to an hour, then counts as missed. It can still be marked as taken on Today.
- For "every X hours", a dose taken more than 30 minutes off its time moves the later alarms, so they still come X hours after it was really taken. Skipped and missed doses don't move anything. A course keeps its number of doses. Each medicine can turn this off.
- "Every X hours" counts real hours. Daily and weekday doses keep their clock time when you travel.

The Lexend font is under the SIL Open Font License; see `licenses/`.
