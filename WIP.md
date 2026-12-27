# WIP — handoff

## 24 Dec 2026: v0.14.1 (code 20), Exercise guide shortcut, branch `guide-shortcut`

Mayur could not find the exercise help. Now: Menu has Workouts and Exercise guide rows, and Today shows the Exercise guide strip on days when no workout is offered (after training, rest days). `ExerciseGuide` and `GuideCard` in `WorkoutScreen.kt` are public so `PagerScreen` can open the guide without the Workout screen.

Checked on an emulator with demo data (menu rows, guide from the menu, Today strip after a finished workout). Not on a phone.

**Replaces 0.14.0, which Play rejected on 25 Dec** (Health Connect, Excessive Data Access: ElevationGained, FloorsClimbed, SkinTemperature; the reviewer could not find them in the app, likely because their tiles only show when there is data). 27 Dec: the Play manifest now removes all three; the GitHub build keeps them. On Play the morning alert uses resting heart rate and breathing rate only. 341 Play unit tests pass and the unsigned bundle no longer lists them.

Released 27 Dec: `main` and tag v0.14.1 pushed, GitHub release public, code 20 live on Play internal testing. Code 20 for production (full rollout) and Closed testing - Alpha, the store description and the Health apps form were submitted for review the same evening; managed publishing is off, so they go live on approval. The Health apps form still asks about the three types while codes 11 and 18 are active, so those answers now say the permission was removed in code 20. Data safety still says no data is collected (15 Oct); true while Premium is not on sale, so update it before Premium launches. Trader status is due by February 2027.

27 Dec, late: Play's quick checks passed and all four changes are in review (Google says usually up to 7 days). Do not edit the listing or forms until it answers.

The Pixel now runs the GitHub 0.14.1 APK, installed over USB after Mayur uninstalled the Play 0.13.0. It opened to the welcome screen; nothing else is checked. Play cannot update it (different signature): moving to the Play build means uninstalling, which clears settings, routine and workouts. Mayur's Google account joined the internal test, but Play was still removing it from the closed test and showed no Install button at 11:23 PM.

Open: check the rest alert's sound and vibration with the screen off on the Pixel; import the routine again under Settings › Routine (copy on the Mac in Documents, `fitdash-routine.json`, age not checked).

## 24 Dec 2026: v0.14.0 (code 19), workouts, exercise guide and rest alert

Gym or home, five exercises (legs, push, pull, hips and back, core), swaps, moving figures with steps, set and rest timer, next target from last time, muscle map, routine tick, saved to Health Connect as strength training. 54 exercises in `metrics/Exercises.kt`; plans and progression in `metrics/Training.kt`; `settings/WorkoutStore.kt` keeps `workouts.json`, including a workout under way. Figures and steps are our own: free-exercise-db's images are not public domain.

Exercise guide: search or browse every exercise from the Workout screen, also mid-workout. Figures have a full body with the working muscles darkening; `Figure.tempo` gives each exercise its lifting pace and cues. `background/RestService.kt` (a short foreground service, three minutes at most) counts a rest down with the screen off or another app in front.

Checked on an emulator: whole gym workout, restart mid-workout, Calm, Night at 1.3x text, Bold, real Health Connect save, late save, delete, missing permission. Not checked: a real phone, the rest beep and alert sound, the routine tick on screen (unit-tested only).

On Play internal testing since 24 Dec, 12:34 PM; no tag or GitHub release yet. v0.13.0 is live in Play production.

Production release (full rollout), new store description and Health apps form sent to Play for review together on 24 Dec; rejected on 25 Dec, see 0.14.1 above. Rest alert sound and vibration are still unchecked on a real phone. If a watch records the same session, both show in the list; overlapping minutes count once.

## 23 Dec 2026: v0.13.0 (code 18) prepared on `next-0.13`, not pushed or tagged

- Routine carried over from the `routine` branch (8080cff, now superseded): Settings › Routine to create, paste, import or edit; prompt card on Today; Routine tab on Log. Reminders run at each item's time through a one-time job (`Reminders.scheduleRoutine`), and an unanswered item no longer blocks later ones. The AI prompt asks to leave medicines out, since WorkManager can run late.
- #6: `NOT_SHARED` in Copy.kt names what Samsung Health, Garmin Connect, Zepp and Fitbit leave out, from Google's help pages 14236613 and 14506680. Mi Fitness and Huawei had no source, so they keep the neutral wording. Empty Focus tiles say why.
- Ask AI shares 7 days unless "Ask AI shares full history" is on.

- The Play build cannot log protein, so a "protein" item there is ticked by hand.

Checked on an emulator in both flavours, with file import, paste, 1.3x text and the Night and Bold looks. Not on the Pixel: Mayur wants the Play version there, not test builds. 0.12.1 is staged in Play Console. Next: push, tag v0.13.0, upload the AAB to the internal track and try it from Play.

## 23 Dec 2026: v0.12.1 (code 17) released from `ui-polish`

Commits e81fa02 (UI review) and 52ab4ac (sleep log says Saved only once Health Connect has the night). Then:
- **Lost nights, also in 0.12.0:** `Merge.kt` split sessions by end while Health Connect reads by start, so a night begun before the cutoff midnight vanished about two days later until the weekly full read. Now split by start.
- A night logged or removed further back than two days is read back at once (`rereadFrom` in TodayViewModel).
- Bedtime reminder (#22): `windDown` in `metrics/Reminders.kt`; the hourly ReminderWorker queues one run for the exact time. Not built: skipping when already asleep, because Health Connect only gets the night after waking.
- Sunday recap (#23): 6 to 10 PM, needs background access, opens Trends on today.

Checked on an emulator with real Health Connect. On the Pixel: updated from 0.11.3 with data kept, full read in about 30 s, week strip filled in. When testing, never wind the clock back: Health Connect's quota goes hugely negative and every read is refused.

If Health Connect refuses a read for quota, the cache is kept and Today says "Couldn't refresh" (`isReadRefusal`), instead of saving the gaps.

`NumberWithUnits` fades instead of sliding: the slide moved the baseline and left changed numbers crooked. Next: upload the AAB from the GitHub release to Play (no `PLAY_SERVICE_ACCOUNT_JSON` secret, so CI skips it), then check on the Pixel: older nights, bedtime reminder on time, Sunday recap wording.

## 16 Dec 2026: v0.12.0 (code 16), gym sets and muscle map

Built from `docs/superpowers/plans/2026-12-15-gym-sets-muscle-map.md` on branch `gym`, fast-forwarded into `main`. fitdash reads `ExerciseSessionRecord.segments` (no new permission) into `Workout.sets`; `metrics/Strength.kt` maps Health Connect lifts to muscles. Workout sheet has a Sets card; Activity has a Muscles card and sheet drawn from MuscleMap (MIT, `tools/musclemap/build.py` → `assets/muscles.tsv`). Snapshot cache version 3, so the first open after updating does one full read. Checked on the Pixel with demo data only, in the Night look.

Not yet checked: a real openGym session (Mayur logs one), the Calm and Bold looks. No kilograms: Health Connect has no field for load. 0.12.0 includes 0.11.3, so 0.11.3 does not need its own Play upload.

## 10 Dec 2026: v0.11.3 (code 15) ready on `food-body`, `main` fast-forwarded, nothing pushed

New since 0.11.2: Food log (kcal target, recent foods, Indian presets, search over `assets/foods.tsv`: 677 INDB dishes at standard portions plus 566 mealmate estimates marked "about"; rebuild with `tools/foods/build.py`), waist and chest on Body, weekly review food row. INDB has no declared licence and the authors were not contacted (Mayur's choice); credit is in Settings → About.

First-read hang fixed and checked on the Pixel: Health Connect serves reads on one system_server thread (`hc-fg-0`) and finishes them even after fitdash is killed. The week is now saved before the full read (1f45cc2), and daily sums are asked 30 days at a time with burned calories for 30 days only (f461aaa). A cold start with no cache now finishes the full 180-day read in about 64 s, where before it ran more than 8 minutes. Trade-off: the calories chart has no burned calories older than 30 days.

Next: Mayur pushes `main`, `food-body` and tag v0.11.3, then uploads the AAB. Later: per-workout sums cost about 7 s of the week read (aggregate only the last few, rest on open); meal chips in the food dialog cut off ("BREAK", "DINNE"); Routine rebase.

## 4 Dec 2026: v0.11.2 (code 14) submitted to Play production review

`speed` is pushed and `main` is fast-forwarded to it; tags v0.11.0, v0.11.1, v0.11.2. Production review submitted 4 Dec with full rollout and managed publishing off, so it goes live on approval. The listing was submitted with it: Breath icon and feature graphic (both labelled AI-made), new description, and 8 screenshots of the three looks from demo data (`adb shell am start -n app.fitdash/.MainActivity --ez demo true`, cropped to 1080x2160). Play required Billing Library 8.0.0 (code 12 was rejected). Premium shows as "Coming soon" in Settings until the `premium` product exists in Play; create it only after the brief server is deployed. Code 14 also fixes white status bar icons on the light looks when the phone is in dark mode (the splash reset them).

Still not confirmed on the Pixel: the full 180-day read finishing and saving after the rate-limit and background fixes (ecb88d0). Check Data safety now that the Play build has internet and billing.

## 3–4 Dec 2026: Pixel 9a testing on `speed` (still not pushed)

Commits since 9978edc (local only):
- af63875: on first run with no cache, Today shows after a 1-day read (about 6 s on the Pixel), then a 7-day read, then a 30-day read, while the full read runs. Steps, distance, calories and the other daily-total types are no longer read as raw records; their totals and sources come from aggregates. Per-workout totals are aggregated only for the last 7 days.
- d79fd5a: a "New: three looks" card on Today for people updating (`looksSeen` pref), until they pick a look or tap Done. Mayur picked Bold.
- df7822d: touch read-outs on the resting HR and HRV trend lines and the sleep stages chart.

Uncommitted: temporary `fitdashT` timing logs in `health/HealthReader.kt` (in readAllOrEmpty, plus "aggregates done"). Remove them before committing.

Open problem: the full 180-day read (days=null) still had not finished after more than 3 minutes, so `files/snapshot.bin` never saves. Health Connect keeps serving 5000-record pages at about 0.8 s each, so one type still holds a huge number of records (heart rate is the likely one). Next: with the phone unlocked and fitdash open (switch on Developer options → Stay awake, or `adb shell svc power stayon usb`), run `logcat -v time fitdashT:W fitdash:W '*:S'` during a cold start, find the heavy type, then cap it or save the snapshot in steps. Then remove the logs and commit. Also: the looks card is tall, and its Done button can sit behind the bottom bar.

Learned on the device:
- Health Connect reads only work while the app is in front and the phone is unlocked. Otherwise they throw SecurityException ("from other applications", or "Caller requires READ_HEART_RATE"). A failed background full read once saved an empty snapshot (1942 bytes).
- Health Connect can wedge for one app (reads hang, its rate-limiter entry in `dumpsys healthconnect` stops updating), likely after a huge read was cut off by reinstalls. Restarting the phone fixed it.
- Pixel serial 58281XEBF6BD93. Always set ANDROID_SERIAL, because the `sitekitab` emulator is also attached.

## 2–3 Dec 2026: premium revamp on branch `speed` (worktree ~/thepsygeek/fitdash-speed), nothing pushed

Goal (Mayur): a full Android competitor to Bevel (iPhone only). Premium at ₹49/month for the first 12 months, then ₹99 (yearly ₹399 first year, then ₹799), honest intro offer. AI brief on Claude Haiku 5.5, used sparingly; deep questions go to the user's own Gemini/ChatGPT through Ask AI. Morning summary notification as the daily trigger (Hooked).

Done on `speed`: speed fixes (weekly full read, per-minute HR), AI brief (debug builds only, key from `anthropic.key` in local.properties, debug-only INTERNET), morning summary notification, Breath icon, three looks (Calm, Night, Bold) chosen on first run with their own fonts, Today per look in Focus, dark status icons on light looks, first-run morning summary page (asks notifications; background read asked once Health Connect is granted, declining turns the summary off), insight of the day, R8 + startup profile (release APK 3.7 MB, checked on emulator in phone-only mode).

Also done 2–3 Dec night: paywall sheet + Play Billing (`billing/Premium.kt`, `ui/PaywallSheet.kt`; Settings entry shows in debug builds only), Play 512 icon, feature graphic and docs/logo.png in the Breath design, and `server/api/brief.ts` (Vercel function: verifies the Play subscription, then calls Haiku 5.5; typechecks, NOT deployed). Training load already existed (Activity page, Fitness.kt), so it was not rebuilt.

Later the same night (3be6fd7): the Play build now does Premium for real. It has INTERNET and billing; the GitHub APK still has neither (billing pulled in Google datatransport, which adds INTERNET, so billing is Play-flavour only with stubs in src/github). The Play release `fetchBrief` POSTs the purchase token and summary to https://fitdash-brief.vercel.app/api/brief. Today's "Get today's AI brief" link opens the paywall when not subscribed. Privacy policy (docs/privacy.html, dated 3 Dec) and the Play description are updated for Premium.

3 Dec, 2 AM check: nothing left that can be done without Mayur; tests, debug build and lint pass at 9978edc.

Blocked on Mayur (the auto-mode classifier refused the Vercel deploy and the git push):
1. Push: `git push -u origin speed` from ~/thepsygeek/fitdash-speed.
2. Play Console → fitdash → Monetize: set up a Google Payments merchant account (bank and tax details). Then create subscription `premium`: base plans `monthly` ₹99 and `yearly` ₹799; offers ₹49 a month for 12 months and ₹399 for the first year (optional 7-day trial). Add a licence tester.
3. Deploy: `cd server && vercel link --project fitdash-brief --scope shipthisinc && vercel env add ANTHROPIC_API_KEY production && vercel env add PLAY_SERVICE_ACCOUNT production && vercel deploy --prod`. If the project URL is not fitdash-brief.vercel.app, change BRIEF_URL in app/build.gradle.kts.
4. Service account: Google Cloud → create a service account and JSON key, then Play Console → Users and permissions → invite its email with "View financial data". Paste the JSON as PLAY_SERVICE_ACCOUNT.
5. Play Console: update Data safety (health info and app activity sent for the brief, encrypted in transit, not shared, not used for ads) and the content declaration for financial features before releasing the build with Premium.
6. Release: bump to 0.11.0 (code 12) with a changelog, tag, upload the AAB.

Not checked on a device: the paywall sheet (the shared emulator was in use by another session), the morning summary end to end, the release build with real watch data.

Emulator note: the `sitekitab` AVD is shared with other sessions; they may switch apps under you.


Last updated: 2026-11-12. Released: **v0.10.0** (tag `v0.10.0`, code 11) on GitHub and Play internal testing; Play production is still v0.9.0 (code 10). Site: https://mayurrawte.is-a.dev/fitdash/

## 12 Nov, later: v0.10.0 released

Tagged `v0.10.0` (code 11); CI built it and the GitHub release is public, so the site's APK link serves 0.10.0. Dark mode is now neutral (white accent, greys; purple only in sleep stages and the water bottle). Play: code 11 is live on internal testing. Saved but NOT yet submitted in Publishing overview: the Closed testing - Alpha release of code 11 and the Health apps declaration (ACTIVITY_RECOGNITION justified; Steps and Sleep answers mention phone-only writes). Mayur has to press "Submit 2 changes for review" himself. Production stays on 0.9.0 until phone step counting is seen working on a real phone.

Checked on a read-only emulator (API 35, no data): name, slides, Focus choice, Health Connect permissions, the no-data screen, "Use my phone instead", saving and removing a night, the second-night guard, water. Not checked anywhere: phone step counting.

Still to do: Play screenshots from sample data (needs a debug-only demo data source; `ui/PreviewData.kt` has sample days), the website restyle, trader status by 1 Feb 2027.

## 12 Nov: v0.10.0 prepared on `main`, not tagged

`main` now also has the darker dark mode (near-black, hairline cards, Geist Mono numbers), the first-load fix (156 s to 95 s on the Pixel 9a debug build; what is left is Health Connect handing over 30 days of heart rate), Focus mode on Today with a switch in Settings, and first-run slides ending on the Focus or Advanced choice. Version is 0.10.0 (code 11) with `changelogs/11.txt`. Not tagged: tagging starts the release build.

Checked on the Pixel 9a: the slides, the choice, Focus Today, the darker look, the second-night guard. Not checked: phone steps with no watch data, the no-data screen, light mode with the new card borders.

Known: a save killed part-way leaves a `snapshot*.tmp` in the app's files that is never cleaned up. The Recovery tile's HRV chip can say "below usual" while the HRV tile says "in your normal range". In phone-only mode the Today Sleep card still says "Check your data sources". Next for speed: show recent days first and load the rest behind.

## 11 Nov: phone-only on `main`, not released

`main` (06b5a52, pushed 9 Nov) has phone-only mode: "Use my phone instead" on the no-data screen, phone step counter saved to Health Connect, sleep typed in on the Log tab, and copy that points to the Log tab. Also the no-data screen scrolls and the Log tab refuses a night that is already in Health Connect. The `phone-only` branch is merged and can be deleted.

Checked on the Pixel 9a (debug build, Fitbit data present): the Phone only toggle, the activity permission, the Log tab Sleep section. Turning the mode on re-reads everything with a spinner for about a minute. Not checked: phone steps with no watch data, the no-data screen, saving and removing a night.

Release as v0.10.0: bump `versionCode`/`versionName`, add `changelogs/<code>.txt`, tag. Upload the AAB by hand. Before review, update the Play Health Connect declarations for WRITE_STEPS and WRITE_SLEEP and justify ACTIVITY_RECOGNITION; expect another Google review. Do not claim no-tracker support anywhere until v0.10.0 is live.

Darker dark mode (ground `#08070C`, cards `#14121C`, night splash to match) is uncommitted on the `darker-dark` worktree; mockup at https://claude.ai/artifact/42swtc1Av4jTwFbCJG4Q9t.

Open: Play screenshots are still the 0.4 ones; check Android vitals; trader-status declaration due 1 Feb 2027; a Reddit post for r/androidapps is drafted, to post after v0.10.0. Play Console is in the Chrome profile "Mayurs MacBook Pro" / "Browser 2", account u/1 (rawte.mayur), developer SNX Studio. The listing name stays "fitdash: Health dashboard".

Toolchain: JDK 17 is gone. Use `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home` and `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true` (Gradle downloads time out otherwise).

## 1 Nov: applied for production access

All three criteria were ticked on the dashboard (closed release published, 12+ testers opted in, 14 days), and Mayur submitted "Apply for production" on 1 Nov. Google's review usually takes up to 7 days. Answers given: testers were friends and coworkers (some as a favour), recruiting was "Difficult", engagement mixed, feedback led to water logging and the v0.4 to v0.9 UI rework; audience is adults with a tracker, no ads, no account, data stays on the phone; expected installs 0–10K. The readiness answer claims Play vitals show no open crash issues, which was not checked before submitting; check Android vitals → Crashes and ANRs.

2 Nov: Mayur reports v0.9.0 is a good build; the device checks owed under 29 Oct are treated as done.

Until Google replies, do not edit the listing or declarations. After approval: promote v0.9.0 from Alpha to Production as a staged rollout, then rename the listing and replace the 0.4 screenshots.

## 29 Oct: v0.9.0 (code 10) released

The `redesign` and `polish-0.9` branches were merged into `main`, 263 unit tests pass, lint has no errors, both flavours build. Tagged `v0.9.0` and pushed; CI built the APK and Play AAB onto the GitHub release. Play: published to internal testing at 16:15, then promoted to Closed testing - Alpha and sent for review (quick checks, then Google's review, usually within 7 days). Production access: 12 testers opted in for 11 of the required 14 days on 29 Oct, so "Apply for production" should unlock around 1 Nov if nobody opts out. Shipped since v0.8.0: first-run name with a greeting and an initial avatar; dark mode (system, light, dark) with the widget following; a Log tab with instant water logging and journal tags (protein and caffeine on the GitHub build only); score chips that show what moved recovery, sleep and regularity, tappable to the metric; tag patterns on Trends after ten tagged days; a sleep debt chip and a bedtime target on Sleep; a weekly review on Today at the start of the week; an opt-in morning check for overnight vitals outside your usual range; a day timeline card on Today; CSV export of the daily table and raw data from Settings.

Polish in this release: the alert quotes the same usual range as the metric sheets and respects °F; the journal saves off the main thread and a damaged file no longer crashes the app; the splash follows the app's theme on Android 13 and later; the bedtime target appears after three nights.

Migration: existing users on the old Teal or Graphite themes now follow the system setting. The name step shows once after the update. On the GitHub build, protein and caffeine logged before the nutrition permission are written once it is granted.

Checked on the Pixel 9a (Android 16) in dark at the phone's font scale: installs over 0.8.0 with data kept, the name step shows once, Today, the timeline, the Sleep page, chips and the bedtime line render; a tap 8 dp above a chip opens its sheet. The check found two dark-mode bugs (bottom bar label leak, near-white day tiles) and the duplicate date control on Today; all three are fixed in this release but not yet re-checked on the phone. Still owed: light mode, 1.3 font scale, the dark splash with the phone in light, the week review "×", chip taps in the gap between rows and below the last row, the bedtime picker on a small screen.

## 26 Oct: v0.8.0 (code 9) released

The three branches below were merged into `main` (one import conflict in `TodayPage.kt`, both sides kept), 190 unit tests pass, lint has no errors. Tagged `v0.8.0` and pushed; CI built the APK and Play AAB onto the GitHub release. Play: published to internal testing at 22:57, then promoted to Closed testing - Alpha and submitted for review (quick checks, then Google's review). Not yet checked on a phone; Mayur will test the Play build.

Next, filed 26 Oct as issues and on the project board https://github.com/users/mayurrawte/projects/3: #22 bedtime reminder, #23 Sunday weekly recap notification, #24 morning readout as a notification, #25 monthly sleep profile, #26 a daily focus card on Today (the "looks stale after a few days" complaint). A medicine reminder was considered and dropped (no Health Connect data, off the calm-dashboard angle).

Open questions: the streak chips shipped in 0.8.0 go against "No streaks" in `docs/research/2026-10-16-behaviour-science-notes.md`; keep, soften or remove? Issues #17, #18 and #19 shipped in v0.7.1 but are still open.

What was on the branches:

- `loading-progress` (2 commits): the reader reports each record type as it lands; the first-run screen fills a ring around the orb with "Sleep · 7 of 24", and the sync row shows a small filling ring, then "Up to date ✓" for 2 s. Then microinteractions: MiniRing glides to new values, NumberWithUnits rolls numbers on change, pull-to-refresh haptic at the threshold.
- `reminders` (2 commits): Settings → Reminders. Water reminder (hourly worker, waking window from today's wake-up and the sleep goal, only when behind pace, 2 h apart, "+250 ml" action writes from a receiver) and Move nudge (needs background access; under 250 steps in the last hour with step data under 30 min old). Adds POST_NOTIFICATIONS. Then streak chips on Today (steps, sleep, water; milestones 3/7/14/21/30… pop once).
- `icon` (1 commit): option A, an ink ring with a glowing spark on a peach gradient squircle; splash and fastlane icon.png match. `docs/logo.png` still shows the old ring and the old name.

To check on the Pixel: number roll keeps the baseline with the units, the sync-row ring, whether the +250 ml write works from the background (Health Connect may refuse; it then says "Couldn't log water"), the icon under every launcher mask and as a themed icon.

Rename: display name to change (package stays app.fitdash); name not picked yet. Edit the Play listing only after applying for production (~1 Nov), as a title like "Name: Health & Sleep Dashboard". Research 26 Oct: Fitbit's move to Google Health (May 2026) lost Sleep Profile, badges, hourly move reminders and the stress number, which suggests positioning fitdash as the calm dashboard Fitbit users lost.

## v0.5.0 in the working tree, uncommitted

Spec: `docs/superpowers/specs/2026-10-12-fitdash-v0.5-design.md`. Implemented and unit-tested, not yet run on a device: workouts (rows, sheet, active minutes from sessions), heart-rate card and sheet, `READ_HEALTH_DATA_HISTORY` with a 6M trends view, blood pressure with diastolic, sleep efficiency / awakenings / latency, partial-day Movement delta, 11 sp type floor, 48 dp tap targets, drawn icons instead of text glyphs, 2-minute reload window on resume. Version bumped to 0.5.0 (code 5) with `changelogs/5.txt`.

Toolchain on this Mac: `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`, SDK at `/opt/homebrew/share/android-commandlinetools` (platform 37.0, build-tools 37.0.0). `local.properties` is git-ignored and points there.

Later the same evening, also in the working tree: Pastel, Techno and Sunrise removed (stored values fall back to Teal), redesigned sleep and steps headers (smaller arc, score colour, glowing tip, count-up), a stepped hypnogram with lanes, last-7-days week strip, press-scale and haptics on every tappable surface, animated trio numbers and water bar, theme crossfade, and new settings (24-hour time, lb, °F, reduce motion, haptics, which cards to show). Splash exit guarded against a null icon view (the v0.4.0 launch crash in logcat).

Device-checked so far on the Pixel (debug build, Graphite): first-run permission flow, Today, Sleep, Activity, Trends, Settings, workout rows and heart-rate card render with real Fitbit data; no crashes from the new build. After the UI pass, also checked on the Pixel: the new Sleep header and lane hypnogram, the steps gauge, the heart-rate card with sleep and workout shading, the Settings toggles. Still unchecked: 1.3x font scale, the workout sheet, Trends 6M after granting history.

Known: a full Health Connect read takes 20–30 s on this phone with 30 days of Fitbit minute-level heart rate (the loading orb shows that long on a cold start). Worth caching the snapshot on disk or using the changes API in v0.5.1.

Also in the tree now: an on-disk snapshot cache (instant open after the first run; incremental reads from two days before the last read, parallel per type, full read once a day), a "Data up to … · Sync Fitbit" row on Today that opens the wearable app and refreshes on return, a hero orb that shows sleep or steps while recovery calibrates, a four-tile glance grid replacing the trio, Settings → Feedback rows that open prefilled GitHub issues, and a backlog of 14 issues in `docs/issues/`, with `docs/issues/ISSUES.md` (all in one), `LINKS.md` (prefilled new-issue links) and `scripts/file-issues.sh` for a laptop where gh is logged in.

Latest pass (13 Oct, early): numbers typeface setting (Inter / Space Grotesk / Instrument Serif, OFL, bundled), Graphite mint accent, tiles without hairlines, Today restructure (orb 172 dp, action card under the glance grid, workouts folded into one expandable row, compact water row), and chart touch: tap shows a value for 2.5 s, press-and-hold then drag scrubs, on the heart-rate line and every bar chart.

Final pass (13 Oct): sleep score is now four parts (duration 50, efficiency 15, restoration 20, restfulness 15; duration alone without stages) and the sleep sheet shows them. All 7-day, 30-day and 6-month charts are smooth monotone curves with a gradient, dots, a goal line and tap readouts; hourly steps are pill bars. Calibration shows seven dots filling night by night. Status words are 12 sp. A one-night chart says "one day so far".

Not done: fresh Play screenshots from this build (`fastlane/.../phoneScreenshots` still shows 0.4 mockups; pad a 1080×2424 capture to 9:16 with `sips --padToHeightWidth 2424 1363 --padColor 050909`), the typeface picker, workout sheet and Trends 6M were not seen on the phone, and nothing is pushed.

## Soft theme (13 Oct evening, uncommitted, not run on a device)

A light pastel theme modelled on two Dribbble references, now the default for fresh installs (existing installs keep their saved theme and Inter numbers). It has a `#F2F3F0` ground, white 28 dp cards, tiles tinted sky, sage, lavender and peach (`Tint` + `TintScope` recolour the text inside), a dark icon-only dock in place of the glass nav, a peach week-strip pill and date chip, and a white hero card with a ring in place of the orb. Outfit (OFL, bundled) is used for body and labels on Soft and is a fourth numbers option. Status-bar icons go dark on Soft, and on Android 13+ the splash colour follows the theme from the next cold start. Two Soft previews are in `PagerScreen.kt`. To check on the Pixel: every page, every sheet (they use `bgMid`), the share card, chart dots and gauge tips on white, and labels that are still uppercased in code.

## Device check, 16 Oct (Pixel 9a, Play debug build of v0.7.0)

Checked and fine: first-run Health Connect flow (history prompt, then the permission sheet; 23 of 24 granted, background off by design), Today with the calibration countdown, Sleep page with the one-night line and the calibrating Regularity card ("4 of 5 night pairs"), Trends Fitness tiles (VO2 estimate after setting age, sleep-debt strip, training load marker), Settings Gender dropdown and Show sleep score toggle, score hidden on Sleep (hours with "calibrating" chip), the theme menu readable on Soft in dark mode (the v0.5 bug), Soft light and Soft dark, Midnight Teal.

Not checked: Fitness age and Resting kcal (no weight in Health Connect on this phone), the Regularity card past calibration and its sheet (needs a fifth night pair), Reduce motion, Graphite.

Noted: the "Grant access" button can look stuck after the Health Connect sheet returns, because the first full read takes 20–30 s with no change on screen until it finishes. The loading screen should take over as soon as permissions return. Also the Height tile on Trends shows "1.5 M" (a Health Connect value) while BMI says "Add height in Settings"; worth reconciling.

## Not yet checked on a device

- v0.5.0: everything above. Watch the first-run permission screen (now asks for "read older data"), the heart-rate card with Fitbit's 1-minute samples, the workout sheet, Trends 6M after granting history, and every page at 1.3x font scale with the larger labels.

- v0.3.0: tap any card to open its detail sheet; calmer Trends colours.
- v0.4.0: water card (+250 / +500, undo), height dialog, BMI tile, snackbar when a Health Connect write fails.
- Play build: the permission screen should list 20 permissions.
- Week strip: tapping a day should switch the date (failed once in testing).
- Before installing the release APK, uninstall the debug build (the signatures differ).

## Waiting on data

- The Fitbit Air has only written Sleep, Steps and raw heart rate so far. After a full night's sleep, open the Fitbit app, then check fitdash's ⓘ Data sources for HRV, SpO2 and resting heart rate. If they come through, tune `metrics/Tuning.kt`.

## Play status (18 Oct)

- v0.7.1 (code 8) is live on both the internal track and the closed "Alpha" track; Google approved the closed release within the hour on 18 Oct. Testers get it as a normal Play update.
- The dashboard shows the "at least 12 testers opted in" criterion met; the 14-day clock runs from about 17 Oct, so "Apply for production" should unlock around 1 Nov if the count holds. The tester list has 21 addresses.
- Installed audience was 4 devices as of 17 Oct (statistics lag a day or two). Nudge testers to install from the Play listing after opting in; the production criterion counts opt-ins, not installs.
- GitHub release v0.7.1 is published; `main` is pushed and in sync.
- Backlog is on GitHub as issues #3–#21 (`docs/issues/` is the archive). Next in order: accessibility pass (#16), visual system with new icon (#20, #14), if-then plan (#21), reminder (#12), Today hero with contributors (#5), journal tags (#8).
- Phone: the Pixel 9a has the v0.7.1 Play debug build with age and gender set; its screen timeout was raised to 10 min during the device check and not restored.

## Play (15 Oct)

Own personal developer account (SNX Studio). App `app.fitdash` created, all declarations and the store listing done, v0.5.0 (code 5) live on internal testing and on the closed "Alpha" track with the "fitdash testers" list (14 people added). Everything sent to Google for review on 15 Oct; reviews take up to 7 days. Production needs 12 testers opted in to the closed track for 14 days, then "Apply for production".

- Play App Signing uses a Google-generated key; the local keystore is the upload key. Play and GitHub builds therefore have different signatures.
- Back up `~/.android/fitdash-release.jks` and `~/.android/fitdash-release-credentials.txt` to a password manager.
- Do not edit the listing or declarations while the review runs; each edit restarts it.
- v0.7.1 (code 8, this tree): loading takeover after permissions (#17), baseline line and NSF sleep range (#18), morning readout and calibration countdown (#19).
- v0.7.0 (code 7, tagged, on GitHub): sleep regularity card, calm single-night framing, show sleep score toggle (`docs/superpowers/specs/2026-10-16-fitdash-sleep-regularity-design.md`). Research behind the roadmap: `docs/research/2026-10-16-behaviour-science-notes.md`.
- v0.6.0 (code 6, tagged, on GitHub): fitness cards (`docs/superpowers/specs/2026-10-15-fitdash-fitness-cards-design.md`), gender setting, No data screen with app buttons, device-neutral copy, Soft dropdown fix. Upload to the closed track after the review approves.

## Later

- Splash screen is always teal, so other themes flash teal before the app loads.
- MCP server (v3, opt-in, local Wi-Fi only).

## Release steps

Bump `versionCode` and `versionName` in `app/build.gradle.kts`, add `fastlane/metadata/android/en-GB/changelogs/<code>.txt`, tag `vX.Y.Z` and push the tag. Build with JDK 17.

The workflow's Play upload step is skipped because the repo has no `PLAY_SERVICE_ACCOUNT_JSON` secret. Upload by hand: download `fitdash-vX.Y.Z-play.aab` from the GitHub release, then in Play Console (account rawte.mayur, developer SNX Studio) Internal testing → edit draft → Add from library (or Upload) → release notes inside `<en-GB>` tags → Next → Save and publish. For Alpha: Promote release → Closed testing - Alpha → Next → Save → Publishing overview → Submit for review. The two warnings (no deobfuscation file, no native debug symbols) are expected.
