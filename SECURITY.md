# Security notes

AndroidNSExporter handles Nightscout tokens/API secrets and LibreView login
credentials.

- Profiles and their secrets are stored in the app's private storage. They are
  not encrypted at rest. Android backup is disabled (`allowBackup=false`).
- Settings export is encrypted with AES-256-GCM. The key is derived from the
  password with PBKDF2-HMAC-SHA256 (120,000 iterations, random salt and IV).
  The password is not stored and cannot be recovered.
- Diagnostic logs are local. Registered passwords, tokens, API secrets and email
  are masked. Logs may contain the Nightscout host and LibreView endpoint, HTTP
  status codes, and a cleaned excerpt of an error response. Successful response
  bodies with measurements are not logged.
- Do not paste real credentials, tokens, exported settings files or unredacted
  logs into GitHub issues. Use a private security advisory if the repository
  provides one.
- The app is not medical software and is not affiliated with Nightscout,
  LibreView or Abbott. LibreView API behavior may change without notice.
