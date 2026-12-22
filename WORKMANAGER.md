# WorkManager experimental branch

This branch is a separate experiment that replaces the platform
`JobScheduler` scheduler with AndroidX WorkManager. It is not part of
`main` and is not merged with `feature/scheduled-export`.

- Branch: `feature/scheduled-export-workmanager`
- Version: `0.9.12-workmanager-2` / versionCode 32
- Dependency: `androidx.work:work-runtime:2.9.1`
- Build: Gradle (Android Gradle Plugin 8.7.3, Gradle 8.9)
- Gradle manifest: `workmanager-manifest.xml` (kept separate so the manual
  `build.sh` manifest remains unchanged)
- WorkManager periodic work is unique per profile, with a network
  constraint. An unchanged interval uses `KEEP`; a changed interval uses
  `UPDATE`.
- Legacy `JobScheduler` jobs from the earlier test build are cancelled on
  the first sync.
- Transient failures (network, timeouts, HTTP 408/429/5xx, invalid/server
  responses, LibreView transport failures) keep the schedule active and
  notify the user. Only permanent failures (validation, authentication,
  wrong device, other HTTP 4xx, Nightscout/app build errors) count toward
  the three-failure pause.

```sh
ANDROID_HOME=/path/to/android-sdk gradle --offline assembleRelease
```

The release APK is unsigned; sign it with the project test keystore before
installing. On ARM hosts Gradle's bundled AAPT2 is x86_64 and needs an
aapt2 override (or a native aapt2); this is a host-specific setting and is
not committed to `gradle.properties`.
