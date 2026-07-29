# JobPocket IEEE RSS MVP

A Kotlin/Jetpack Compose Android app that searches the public IEEE Computer Society Career Center and maintains a local RSS-style feed of newly discovered jobs.

## Features

- IEEE keyword and location search
- Configurable search depth (1–20 pages)
- New-job feed stored locally
- Manual refresh plus six-hour WorkManager refresh
- Android notification when unseen jobs are found
- Unread and saved states
- Duplicate removal
- Original job/apply links
- Resume/document manager
- Android Autofill Service
- Local application history

## Open in the cloud

1. Create a GitHub repository.
2. Upload this folder.
3. Open the repository in Android Studio Cloud or another Android-capable cloud workspace.
4. Sync Gradle and run on an emulator.

## Important

The IEEE Career Center does not advertise a public job-search API. This MVP conservatively parses public search-result pages. A site redesign or access-policy change may require updating `JobSources.kt`. Before publishing commercially, obtain permission or a documented feed/API.

Android periodic work is inexact and may run later than the requested six-hour interval because of battery optimization.
