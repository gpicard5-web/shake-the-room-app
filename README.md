# Shake The Room app

An iPhone app whose job is telling fans about Shake The Room shows: an alert
when a new show is announced, a reminder before each show, and the full
upcoming-shows list. It also has the band logo and bio.

Everything stays in sync with **shaketheroomband.com**. The band keeps
updating the website exactly as it does today; nothing else to maintain.

## How it works

```
shaketheroomband.com/shows.html
        │  checked every 30 minutes
        ▼
Show checker (GitHub Actions, free)  ──► feed/shows.json ──► the app's show list
        │  a show it hasn't seen before?
        ▼
Firebase Cloud Messaging (free) ──► Apple push ──► "New Shake The Room show!" on every phone
```

* **backend/** reads the shows page, writes `feed/shows.json`, and sends one
  push for any newly added shows. The first run only records what's there,
  so fans aren't flooded. Past shows and the site's `@TEST` placeholder
  entries are dropped. If the page ever comes back with no shows at all
  (site down or redesigned), the feed is left alone and the job fails
  loudly instead of wiping the list.
* **feed/band.json** holds the bio, tagline, photo and links shown on the
  "The Band" tab. Edit it on GitHub and the app picks it up on next launch,
  no App Store update needed.
* **ios/** is the SwiftUI app (iOS 17+):
  * **Shows** tab: logo, upcoming shows, pull to refresh, works offline.
  * Show page: directions, add to calendar, share, more info.
  * **The Band** tab: logo, photo, bio, links.
  * **Alerts** tab: new-show alerts on/off, reminders the day before (6pm)
    and/or on show day (noon). Reminders are scheduled on the phone and
    re-synced whenever the list changes.

## What's needed to launch

1. **Apple Developer Program** membership ($99/year) on a Mac with Xcode 16+.
   Needed to send push notifications and publish to the App Store.
2. **GitHub repository** (public, so the app can read the feed) holding this
   project. Turn on Actions. Then set `Config.feedBase` in
   `ios/ShakeTheRoom/Config.swift` to
   `https://raw.githubusercontent.com/<owner>/<repo>/main/feed/`.
3. **Firebase project** (free):
   * Add an iOS app with bundle ID `com.shaketheroomband.app`, download
     `GoogleService-Info.plist` into `ios/ShakeTheRoom/`.
   * Project settings > Cloud Messaging > upload your APNs key (.p8 from
     developer.apple.com > Keys, with Apple Push Notifications enabled).
   * Project settings > Service accounts > Generate new private key. Paste
     the whole JSON file into the GitHub repo's secret
     `FIREBASE_SERVICE_ACCOUNT` (Settings > Secrets and variables > Actions).
4. **Logo**: drop the logo PNG into
   `ios/ShakeTheRoom/Assets.xcassets/Logo.imageset/` (until then the app
   shows a text wordmark), and a 1024×1024 app icon into `AppIcon.appiconset`.
5. **Bio**: replace the placeholder in `feed/band.json`.

## Building the app

```sh
brew install xcodegen
cd ios
xcodegen            # creates ShakeTheRoom.xcodeproj
open ShakeTheRoom.xcodeproj
```

Set your Team under Signing & Capabilities, then run on a real iPhone (push
notifications don't arrive in the Simulator). For the App Store build, change
`aps-environment` in `project.yml` to `production`.

## Testing the show checker

```sh
cd backend
npm test                                                   # parser tests
node src/check.mjs --dry-run                               # live site, no pushes
node src/check.mjs --file test/fixtures/shows.html --dry-run
```

In GitHub, Actions > "Check for new shows" > Run workflow runs it on demand.

## Keeping the website parseable

The checker reads lines shaped like the ones on the site today:

```
DEC 18, 2026   ARLINGTON, VA @THE RENEGADE   10:00pm - 1:30am
```

Month abbreviation, day, year, then `City, ST @Venue`, then the times. Any
styling or layout around that is fine. For "TBD" shows, `@TBD` works and the
fans get a "new show" alert once the real venue is filled in.
