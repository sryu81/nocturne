# Open bugs

Each has a fix built that still has to be seen on the rig, except B12 (cause unknown). Fixed bugs are
listed in `docs/STATUS.md`; full write-ups are in git history (before the commit after `6898ad4`).

| Bug | Symptom | Fix built | Check at the rig |
|---|---|---|---|
| B12 | Ekos stopped itself mid-frame 15 min after a good meridian flip (10-30, 23:35) | None; cause unknown. Ekos file logging is on (`~/.local/share/kstars/logs/<date>/`) | After any unexpected stop, read that log around the stop |
| B11 | Polar alignment overlay speckled (dashed ring, thin lines after JPEG) | Fork `88026c9c7` paints it 5 px and solid; the app draws nothing on it | Run Polar alignment to Select Star, look at the ring and triangle zoomed and not |
| B10 | Goto & center went the wrong way and Stop didn't end the centre loop | "Abort centering" (`align_stop` + `mount_abort`) and Home's emergency stop | Abort centering mid-slew: the slew stops and Align doesn't re-slew |
| B9 | "Plate solve here" slewed to Dec +90° (stale `slewR` solver action) | Solve forces `nothingR` first; goto & center never restores `slewR` | Align set to "Slew to target", Plate solve here: the mount stays put (mount parked) |
| B8 | Finish after a reconnect left the Scheduler running | Unknown Scheduler status falls back to the job list | Reconnect while a job runs, then Finish: the Scheduler stops |
| B7 | Guiding oscillates in RA, no knob in the app | Guiding tuning (gain, pulse, axes) in the Guide sheet | Lower RA gain while guiding: the RA trace settles |
| B6 | A new session started imaging with the cooler off | Cooler on at Start, first sub waits for temperature | First-sub hold (the start step was already seen working) |
| B2 | A held Preview starts the cooler | Note says so; Cancel turns the cooler off unless it was already on | Cooler off, Preview with Enforce temperature, Cancel: cooler off |
| B1 | Plate solve stuck "In Progress" after a failed solve | Stop on the Plate solve page and its menu card (`align_stop`) | Failed solve, Stop: status leaves In Progress. Open: why Ekos never reaches Failed |

Workaround for B1 on the Pi:
`gdbus call --session --dest org.kde.kstars --object-path /KStars/Ekos/Align --method org.kde.kstars.Ekos.Align.abort`
