# ADR-0002: Distribute via GitHub only (no Google Play)

**Status:** Accepted (revised 2026-11-28) · **Decision:** D2 in [00-architecture-review.md](../00-architecture-review.md)

## Decision

ROOT//TO//REAL is distributed **only** as APKs on GitHub Releases. There will be no Google Play release, so Play policies don't constrain the design. F-Droid stays optional.

## Consequences

- No Play Console declaration, video or listing requirements. The in-app accessibility disclosure stays, because users still need to know what the service does.
- F\*CK//DISTRACTIONS may use techniques Play would reject. One example is an optional Iron Mode that also covers the uninstall and accessibility-settings screens during a session. The safety rules from the product brief still apply: emergency calls, the dialer and system UI are never blocked, and every session ends on time.
- Sideloaded installs on Android 13+ meet "restricted settings" for Accessibility. The setup flow guides the user through it.
- Android developer verification still applies to sideloaded apps on certified devices from 2027. Register the package name and signing key before then, or users must use the advanced install flow or adb.
- The signing key must be backed up offline. Losing it blocks updates.
