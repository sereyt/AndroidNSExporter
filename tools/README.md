# Tools

`mock-server.js` is a local Node.js mock for Nightscout and LibreView. It needs
Node.js and has no npm dependencies.

The JVM tests compile against JSON-java. The jar is **not committed** because its
license is not compatible with GPL-3.0. Download:

```bash
mkdir -p tools/lib
curl -L -o tools/lib/json-20240303.jar \
  https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar
```

The Android app itself does not use this jar; it uses the platform `org.json`
classes.

`CoreSmokeTest` also uses `MOCK_ERROR` modes for HTTP-error checks:
`ns_entries_502`, `ns_treatments_503`, `lv_auth_502`, `lv_import_503`,
`lv_auth_reason`, `lv_auth_wrong_device`, `lv_import_no_result`,
`ns_entries_401_once`, `ns_entries_502_once`, `ns_entries_redirect_once`,
`ns_entries_too_large`.

`ValidationSmokeTest` checks the timeout bound and the structured validation
classification.

`PureLogicSmokeTest` covers `TimeUtil.parseTimestamp`, `HttpText`, the 40/400
`Transform` boundaries, `recordNumber`, insulin type and cross-chunk
downsampling via `Downsample`.
