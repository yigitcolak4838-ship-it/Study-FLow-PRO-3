# StudyFlow PRO cross-platform migration

## Goal
Deliver one StudyFlow PRO product experience on Android and iOS. Android remains supported while the iOS app is prepared for App Store review. Both clients use the same account and cloud data.

## Current baseline (branch: studyflow-pro-4.0)
- Android client: Kotlin + Jetpack Compose.
- Data is currently stored locally in SharedPreferences (tasks, weekly plans, lessons, study sessions, profile and settings).
- Excel import uses Android's document picker and an Android-specific XLSX reader.
- PDF library entries currently retain Android content URIs, which are not portable to another device.
- Focus completion alarm uses Android AlarmManager and a BroadcastReceiver.
- No authentication or cloud sync exists yet.

## Target architecture
- Client UI: Flutter/Dart shared application for Android and iOS, retaining the premium purple visual identity.
- Authentication: Firebase Authentication (email/password initially; add Apple/Google sign-in only after platform setup).
- Cloud data: Cloud Firestore, partitioned by authenticated UID.
- PDF files: Firebase Storage; store a cloud object path and metadata, not a device-local URI.
- Offline-first: local cache and a pending-write queue; server timestamps and per-document updatedAt/revision fields for conflict handling.
- Secrets/config: Firebase platform configuration files are environment-specific and must not be committed until a real Firebase project is created and configured.

## Data model (initial proposal)
`users/{uid}/profile/main`
- displayName, dailyGoalMinutes, createdAt, updatedAt

`users/{uid}/tasks/{taskId}`
- title, isDone, createdAt, updatedAt

`users/{uid}/weeklyPlans/{mondayDate}`
- tasks: [{ day, title, isDone, order }], sourceFileName, updatedAt

`users/{uid}/lessons/{lessonId}`
- day, startTime, endTime, subject, teacher, room, completed, priority, updatedAt

`users/{uid}/studySessions/{sessionId}`
- date, minutes, startedAt, completedAt

`users/{uid}/libraryFiles/{fileId}`
- name, storagePath, mimeType, createdAt

## Migration and compatibility rules
1. Do not delete or replace the working Android client while the Flutter client is being built.
2. On first sign-in, offer a one-time import of existing Android local data into the authenticated account.
3. Preserve weekly Excel plans and completion state; never hardcode one spreadsheet's tasks.
4. Upload selected PDF documents to cloud storage only after clear user consent; local content URIs must not be copied to Firestore.
5. Keep focus countdown execution and end-of-session alarms local to each device. Sync completed study sessions and timer preferences, not an in-progress OS alarm.
6. Apply Firestore security rules so a user can read/write only documents under their own UID.
7. Add tests for offline edits, reconnect/sync, duplicate imports, concurrent edits and account sign-out.

## Delivery stages
1. Create Flutter project shell and Android/iOS platform targets; verify a debug build on Android and an unsigned iOS simulator build on macOS CI.
2. Implement authentication, Firestore schema, security rules and offline sync.
3. Port features in slices: profile/tasks, weekly Excel plan, lessons, focus timer/study sessions, statistics, PDF library.
4. Add automated tests and regression checks against the current Android feature set.
5. Configure app identifiers, icons, privacy disclosures, signing and store metadata; submit iOS to App Store review and Android through its release channel.

## External setup required before live sync or App Store release
- A Firebase project owned/controlled by the app publisher, with Android and iOS apps registered.
- Firebase configuration for each platform and deployed Firestore/Storage security rules.
- Apple Developer Program membership, app identifier, signing assets and App Store Connect listing.
- Store privacy disclosures and a public privacy policy describing account and cloud-file handling.

This document records the migration plan only. It does not claim that Flutter, Firebase, cloud sync, iOS signing, or App Store publication is already implemented.
