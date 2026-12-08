# Nocturne — status

What is true now and what is left. Updated 2026-12-07. History is in git: the full plans
(`docs/PLAN.md`) and fixed-bug write-ups were removed in the commit after `6898ad4`; read them there.

## What works

- **Connection** — rig found on the LAN (UDP beacon), message + media websockets with reconnect,
  one client at a time. Maintenance daemon (port 9001): reboot / shut down Pi, set Pi clock,
  sky-atlas tiles. On connect: Pi clock set if > 2 s off, KStars location synced from the phone
  (both skipped while a job runs).
- **Home** — night arc, Ekos start/stop, target + mount card, rig health, session, log,
  maintenance, emergency stop.
- **Gear** — rig profiles (any installed INDI driver; a camera or a mount alone is enough), optical
  trains, scopes, devices with INDI property panels.
- **Controls** — menu of module pages (Mount, Camera, Focuser, Plate solve, Guide; Polar alignment)
  with live one-liners, ACTIVE pinning and STOP on a moving mount.
- **Plan** — search by name ("All", ignores case and spaces) or by type over KStars' catalogues
  (NGC/IC) plus the app's own **Sh2, LBN, LDN, vdB, Barnard** (3,732 objects,
  `tools/build_nebula_catalog.py`; their rise/set is computed on the phone, goto by RA/Dec).
  My targets with RA/Dec input. Altitude chart with the Moon. Framing over an **offline DSS2 sky
  atlas**, with a wide view to drag/twist the frame. Goto, goto & center, add to sequence.
- **Sequence** — the app's job queue, written to `.esq` and synced to the Ekos Scheduler.
- **Frames** — phone copies of captures (keep/cut, select + delete, landscape pinch-zoom viewer);
  **Rig storage**: the Pi's drives, file preview/header, copy/move/delete/rename to a USB stick, eject.
- Unknown values show "N/A"; there are no demo values.

## Rules

- **Capture layout** (`CaptureLayout.kt`, fork `isAllowedPath`):
  `<drive>/Nocturne/<Target>/<YYYY-MM-DD night>/<Type>/<Filter>/…fits`. Roots: SD `/home/soo/Nocturne`,
  USB `/media/<label>/Nocturne`. Night = date the night began (dusk). Not user-editable. Captures
  outside a job go to `Nocturne/Manual`. The file manager only touches `Nocturne/`.
- Copy/move go "to a drive" keeping the relative path; move checksums, copy compares sizes.
- Polar alignment (Setup) and plate solving (Imaging) are separate in the UI.
- The app forces landscape only in the Frames zoom viewer, and restores the phone's setting on close.

## Rig checklist (built, not yet seen on the rig)

1. Ready banner with only a mount or only a camera connected.
2. Frames: select + delete; double-tap → landscape zoom viewer; closing it leaves auto-rotate normal.
3. Plan: "m31" and "sh2 155" under All; Sh2-155 shows "X° max".
4. Goto & center Sh2-155 and a custom RA/Dec target (`mount_goto_rade`) land on target.
5. A bundled target added to the sequence gives the Ekos Scheduler job its coordinates.
6. Wide framing view: drag, twist (direction vs the rotator), turn the phone, "Use this center", goto it.
7. First real capture in the `Nocturne/` tree; the in-use lock during a capture; the no-space notice.
8. Polar alignment full run under the sky, with the fork's wider overlay (B11).
9. Focus frame with HFR and the V-curve; guide chart, RMS and SNR while guiding; live guide-gain
   write (B7); a gain "--" (driver default) write.
10. Mount STOP card during a slew; Abort centering during a real centre loop (B10).
11. Cooler: first-sub temperature hold (B6); Preview Cancel turns it off (B2); Disconnect devices →
    Stop Ekos stops the cooler; "not cooling" at 0% power is real or not.
12. Plate solve: Stop on a stuck solve (B1); "Plate solve here" with Align set to slew (B9, mount parked).
13. End session / Finish after a reconnect (B8); meridian flip resuming capture/align/guide.
14. Phone notification arriving on a locked phone; the monitor service surviving a night on battery.
15. Fork per-line logs for Capture, Focus, Guide, Mount; everything after an Ekos stop/start.
16. Shut down Pi from the app (reinstall the daemon first: `pi-tools/reboot-daemon/install.sh`).

Open bugs are in `docs/BUGS.md`.

## Done

| Plan | What | Built |
|---|---|---|
| 1 | Home tab, tab order Home \| Gear \| Controls \| Plan \| Sequence \| Frames, rig health, phone Log, fork per-line logs, phone notifications (M1–M6) | 2026-10-25 |
| 2 | Controls menu and module pages, live menu, page upgrades, polar alignment page (C1–C4) | 2026-10-27 |
| 3 | Frames as a Pi file manager: USB automount, fixed capture layout + migration, fork file commands, Rig storage screens (R0–R6, L1–L2) | 2026-10-31 |
| 4 | Night fixes: cooler on at start, guiding tuning, polar overlay (N1–N3) | 2026-10-27 |
| — | Bundled nebula catalogues, RA/Dec custom targets, search fixes, framing wide view, zoom viewer | 2026-12-07 |

| Fixed bug | Fix |
|---|---|
| B13 Unpark raised "Mount parking failed" | Patched INDI OnStep driver on the Pi waits 5 s for `:hR#` (`~/cc/patches/indi-onstep-unpark-timeout.patch`; original `/usr/bin/indi_lx200generic.orig`). Reinstalling `indi-3rdparty` undoes it. |
| B5 Mount card said "raw -1" for an unknown pier side | Pier side shown only when East or West |
| B4 Focuser hint showed a fixed "backlash 90 out" | Reads the real backlash |
| B3 Back left a sheet open and acted behind it | Back closes the sheet first |

## Open — app

- Controller split (`docs/REFACTOR.md`): frozen after step 5; steps 6–9 left.
- New sequence blocks start at fixed defaults (300 s × 10, gain 100, offset 50); could start from Ekos.
- Warn when a second client takes over the connection.
- Per-job in-sequence autofocus option.
- Restrict cleartext traffic to the LAN.
- Rig storage needs a refresh tap when a drive is plugged in while it is open.
- The typed-name lookup with a type chip picked still needs KStars' spacing ("M 31").
- "Delete loaded tiles" shows even when nothing is loaded.
- KStars on the Pi has no Sh2 (the app carries it; optional import on the Pi).

## Pi-side tools (`pi-tools/`)

| Tool | Does |
|---|---|
| `reboot-daemon` | Port 9001: reboot, shut down, set time, serve sky-atlas tiles |
| `pier-guard` | Keeps OnStep Preferred Pier Side = East; mount event log; warns on a stuck slew |
| `persistent-journal` | Journal survives reboots and power cuts |
| `usb-automount` | Mounts sticks at `/media/<label>`, `eject` verb |
| `capture-layout` | One-off migration of old folders into `Nocturne/` (done 2026-10-31) |
| `hips-mirror` | Downloads the DSS2 HiPS survey (laptop only) |

Sky atlas: orders 0–4 in the APK (from `~/astro-data/hips/DSSColor`), order 5 via
`tools/push_sky_atlas.sh` or "Copy from rig"; the Pi keeps 0–5.

## Fork and rig

- Fork backlog: `docs/FORK.md`. Rig: reflash OnStep with `PIER_SIDE_PREFERRED_DEFAULT EAST`.
- OnStep forgets Preferred Pier Side on a power cycle (the pier guard re-applies East).
- Recurring: mount faults ~1 s after some slews; CP2102 USB drops; Pi undervoltage warnings (harmless).
- The rig uplink is a 1 GB prepaid SIM: no downloads on the Pi or the rig network.
- The Pi has no RTC: after a power cut, Sync time (the app does it on connect).

## Not planned

Dome control, authentication on port 9000, mDNS, an on-phone plate solver.
