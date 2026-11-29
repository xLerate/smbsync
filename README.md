# Modern SMB Sync MVP

A modern Android application for copying files from local Android folders to SMB network shares with unattended operation and comprehensive logging.

## Project Status

🚧 **In Development** - Phase 1 & 2 Foundation Complete (28/149 tasks)

See [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) for detailed progress.

## Features (MVP)

- **Local Folder Selection**: Use Android Storage Access Framework to select source folders
- **SMB Configuration**: Configure and test SMB2/3 connections with encrypted credential storage
- **Remote Folder Browsing**: Navigate SMB share folder structure
- **Unattended File Copy**: Background operation with foreground service and wake lock
- **Structured Logging**: INFO/WARNING/ERROR/CRITICAL logging with export capability
- **Material 3 UI**: Modern Jetpack Compose interface

## Tech Stack

- **Language**: Java 21 (LTS)
- **UI**: Jetpack Compose + Material 3
- **Architecture**: MVVM with Repository pattern
- **Database**: Room 2.6.1 (SQLite)
- **Configuration**: DataStore Preferences
- **Security**: Android Keystore (EncryptedSharedPreferences)
- **SMB Client**: jcifs-ng 2.1.10 (SMB2/SMB3)
- **Min SDK**: 26 (Android 8.0)
- **Target SDK**: 34 (Android 14)

## Project Structure

```
app/src/main/java/com/modernsmbsync/
├── data/
│   ├── model/              # Domain models (records & classes)
│   ├── local/
│   │   ├── database/       # Room database + DAOs
│   │   └── datastore/      # DataStore preferences
│   └── remote/             # SMB client (TODO)
├── repository/             # Data access interfaces
├── ui/
│   ├── theme/              # Material 3 theme
│   ├── screens/            # Compose screens (TODO)
│   └── components/         # Reusable UI (TODO)
├── viewmodel/              # ViewModels (TODO)
├── service/                # Background services (TODO)
└── util/                   # Utilities

specs/001-local-to-smb-copy/
├── plan.md                 # Implementation plan
├── data-model.md           # Entity documentation
├── research.md             # Technology decisions
├── quickstart.md           # Developer guide
├── contracts/              # Interface specifications
└── tasks.md                # Complete task breakdown (149 tasks)
```

## Quick Start

### Prerequisites

- Android Studio Otter (2025.2.1) or later
- JDK 21 (LTS)
- Android SDK with API 26+ and API 34

### Build

```bash
./gradlew build
```

### Run

```bash
./gradlew installDebug
# or use Android Studio Run button
```

## Development

### Completed Foundation

✅ Data models with validation  
✅ Room database schema  
✅ Repository interfaces  
✅ Utility classes (Keystore, Network, File, Retry)  
✅ Gradle configuration  
✅ AndroidManifest permissions  

### Next Steps

1. Complete UI theme (Type.java, Theme.java)
2. Create MainActivity and AppNavigation
3. Implement User Story 1 (Local Folder Selection)
4. Implement User Story 2 (SMB Configuration)
5. Implement User Story 3 (Remote Folder Browsing)
6. Implement User Story 4 (File Copy Operation)

See `tasks.md` for detailed task breakdown.

### Testing

```bash
# Unit tests
./gradlew test

# Instrumentation tests
./gradlew connectedAndroidTest
```

## Documentation

- **[Implementation Status](IMPLEMENTATION_STATUS.md)**: Current progress
- **[Tasks](specs/001-local-to-smb-copy/tasks.md)**: Complete task list (149 tasks)
- **[Plan](specs/001-local-to-smb-copy/plan.md)**: Architecture and design decisions
- **[Data Model](specs/001-local-to-smb-copy/data-model.md)**: Entity definitions
- **[Quickstart](specs/001-local-to-smb-copy/quickstart.md)**: Developer onboarding guide
- **[Research](specs/001-local-to-smb-copy/research.md)**: Technology choices

## Key Design Decisions

- **Java 21 Records**: Immutable data models (LocalFolder, SmbConnection, FileItem, etc.)
- **Virtual Threads**: Used for retry logic and concurrent operations (Java 21 feature)
- **Foreground Service**: Required for unattended background operation on Android 8.0+
- **Partial Wake Lock**: Allows network activity while device sleeps
- **Room Indexes**: Optimized queries for operation_id, severity, timestamp
- **Exponential Backoff**: Retry policy prevents network storms
- **SAF**: Storage Access Framework for scoped storage compliance

## Constitution Compliance

All development follows the project constitution principles:

1. ✅ **Data Integrity First**: File verification, transaction logs, no silent failures
2. ✅ **Protocol Robustness**: SMB2/3 only, retry logic, connection validation
3. ✅ **Modern Android Standards**: Compose, Material 3, Java 21, AndroidX-native
4. ✅ **Observability**: Structured logging with 4 severity levels
5. ✅ **MVP-First**: Strict scope, independently testable stories

## Contributing

1. Check `tasks.md` for uncompleted tasks
2. Follow the task order (respect dependencies)
3. Refer to `quickstart.md` for development patterns
4. Run tests before committing
5. Update `IMPLEMENTATION_STATUS.md` when completing tasks

## License

[To be determined]

## SMB Server Testing

For testing, you can use:
- Synology NAS
- Windows File Sharing
- Samba on Linux

See `quickstart.md` for setup instructions.

---

**Current Status**: Foundation complete. Ready for UI implementation.

For questions or issues, refer to the documentation in `specs/001-local-to-smb-copy/`.
