# ADR-0003: Iron Mode is a commitment device, never a lock

**Status:** Accepted · **Date:** 2026-11-28 · **Decision:** D3 in [00-architecture-review.md](../00-architecture-review.md)

## Context

An ordinary app on a personal phone can't stop the user from turning off its accessibility service, force-stopping it or uninstalling it. Google Play forbids using the Accessibility API to prevent disabling or uninstalling apps or services, except for parental-control and enterprise apps. On Android 17, Advanced Protection revokes accessibility access from non-accessibility apps. Blocking Settings would also risk locking users out of safety-relevant functions.

## Decision

Iron Mode means: no bypass for blocked apps, early exit only via a cooling-off period (default 3 minutes) plus a typed confirmation phrase, and settings locked for the session. Turning the service off at the OS level stays possible. It is recorded as **Iron broken** and earns no focus XP. Mode semantics are in [08-block-it.md §3](../08-block-it.md).

## Consequences

- F\*CK//DISTRACTIONS never blocks the dialer, emergency functions, System UI, Settings, the launcher or keyboards (08 §5).
- Iron Mode can be made stronger later only through legitimate means: scheduled pre-commitment windows (v1.x), honest history and, as research, device-owner mode on a dedicated factory-reset study device.
- Still open (sub-question of D3): whether the default SMS app is always unblockable. The current default is yes.
