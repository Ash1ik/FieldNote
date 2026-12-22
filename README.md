# FieldNote

FieldNote is an Android app for factory maintenance technicians who need to record equipment faults even when the connection drops.  
It saves reports in Room first and lets WorkManager upload them to Back4app when a network is available.

## Demo and screenshots

No public live demo yet. To try the workflow locally, sign in with a development account, disconnect, save a report, and queue its upload. Reconnect and check that the report moves from **Pending** to **Synced** after server confirmation.

| Sign in | My Reports | New report |
| :---: | :---: | :---: |
| <img src="docs/screenshots/sign-in.png" width="220" alt="FieldNote sign-in screen with work email and password fields"> | <img src="docs/screenshots/my-reports.png" width="220" alt="My Reports with status counts, filters, and synced test reports"> | <img src="docs/screenshots/new-report.png" width="220" alt="New report form with title, location, description, and an Add photo control"> |

Screenshots are from a development build. The My Reports screenshot shows test data.

## The technical problem

Technicians need to record a fault when it happens, not when Wi-Fi comes back. The report must survive leaving the form, and retrying an interrupted upload should not create a second copy.

## Stack and why

| Choice | Why |
| --- | --- |
| Kotlin, XML, Fragments, and View Binding | Use native Android Views and tie rendering to the Fragment's view lifecycle. |
| Room (SQLite) and Kotlin Flow | Persist drafts and pending reports on-device; refresh the screen when local rows change. |
| WorkManager | Queue uploads outside the screen lifecycle and wait for a network connection. |
| Parse Android SDK and Back4app | Provide authentication and remote report storage without maintaining a custom backend. |

## Architecture

```text
Report form → Room → DAO Flow → Reports screen
                ↑                    │ tap pending report
                └── status update ─ WorkManager → Back4app
```

In the reviewed GitHub version, Room drives the Reports list and counts. Back4app confirms uploads; combining remote history with local work is on the roadmap below.

## Hard parts and trade-offs

- **Keep one report across draft and submit.** A unique Room index guards the submission ID, and a transaction promotes an existing draft to `PENDING` instead of inserting a second row.
- **Retry after an interrupted upload.** The worker checks Back4app for the submission ID before creating a record and marks the local row `SYNCED` only after it has a remote object ID. Checking before inserting reduces duplicates, but isn't an atomic guarantee on the server.
- **Local history versus cross-device history.** Keeping synced rows in Room makes them available offline on the same device. The app does not yet populate the screen with reports from other devices.

## Run locally and test

1. Clone the repository and open it in Android Studio. Install Android SDK 37; use an emulator or device on API 24+. The checked-in Gradle daemon configuration requests JDK 25.
2. For sign-in and uploads, use a disposable Back4app project and dev account. Set the local `parse_app_id` and `parse_client_key` in `app/src/main/res/values/parse_config.xml`. Create a `Report` class with string fields `submissionId`, `title`, `location`, and `description`, and configure the permissions for the test account. Don't commit credentials.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.fieldnote.ExampleInstrumentedTest
```

On Windows, use `gradlew.bat`. The selected JVM and device tests are basic checks. `ParseSmokeTest` is a separate live read/write smoke test; configure it for a disposable project and account before running it.

## AI-assisted work

I used ChatGPT to reason through Android lifecycle and background sync, then prepared a Codex brief for the Reports refactor. The brief specified the Room-to-Back4app flow and kept the existing XML layout, navigation, and draft behavior in scope. The proposed refactor is not part of the branch documented here.

## What I would improve next

1. **Move Reports to MVVM.** Keep the XML and Fragment UI. Add a repository for Room and Parse, and a `ReportsViewModel` that exposes one read-only `StateFlow<ReportsUiState>` for rows, counts, filters, and loading/error states. Changing filters should not fetch data again.
2. **Add Hilt after the data boundaries are clear.** Inject the Room database, DAO, repository, and ViewModel dependencies so tests can swap in fakes. Keep upload work inside WorkManager; wire worker dependencies through Hilt when the worker is migrated.
3. **Finish combined report history.** Show local drafts, pending, and failed reports alongside confirmed Back4app reports. Reconcile by `submissionId`, only remove the local outbox row after server confirmation, and keep failed uploads eligible for retry.
4. **Finish the report workflow and test the risky paths.** Add report details and complete optional photo handling. Verify offline drafts, rotation, retries, duplicate prevention, and network recovery. Add server-side uniqueness for the submission ID before relying on retries in production, then record the offline-to-synced demo.

These are planned improvements, not features claimed for the current GitHub build.
