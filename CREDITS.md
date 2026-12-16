# Credits and provenance

AndroidNSExporter is an independent Android/Java implementation by **sereyt**.

## Behavior and protocol

- [`sereyt/nsexporter2libreview`](https://github.com/sereyt/nsexporter2libreview) — Go project by the same author; the Android app is a Java reimplementation of its behavior. The project has no explicit license file at the time of writing.
- [`creepymonster/nightscout-to-libreview`](https://github.com/creepymonster/nightscout-to-libreview) — original Node.js project that `nsexporter2libreview` is based on. It has no explicit license file at the time of writing. No Node.js source code is included in this repository.

## UI and assets

- [`ctqvva/JugglucoNG`](https://github.com/ctqvva/JugglucoNG) — GPL-3.0. Used as a visual/Material 3 reference. No source code or resource files were copied.
- IBM Plex Sans — SIL Open Font License 1.1; see `third_party/IBM-Plex-OFL.txt`.

## Test-only dependency

JVM tests use JSON-java (`org.json:json:20240303`). It is intentionally not
distributed in this repository because of its non-GPL-compatible license; see
`tools/README.md`. The Android app itself uses the platform `org.json` classes
and does not bundle JSON-java.

## License

AndroidNSExporter is licensed under the GNU General Public License, version 3.0.
See `LICENSE`.
