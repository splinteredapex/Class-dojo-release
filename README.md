# Calm Dojo

A calm, personal Android client for ClassDojo (parent account). Unofficial: it uses the same private
endpoints as home.classdojo.com, so it may break if ClassDojo changes them. Personal use only.

## What it does
- **Feed**: class, school and private posts about your child, grouped by day, with filters
  (All / About *child* / Class / Photos), "new since last visit" dots and full-screen photos (pinch to zoom, save to *Pictures/School*).
- **Points**: current total in the header.
- **Calm notifications**: per category (posts about your child, class posts, points) choose *Instant*, *Daily digest* or *Off*.
  Quiet hours hold instant alerts and deliver one summary afterwards. Never more than one notification at a time.
- **Messages & events**: via the built-in ClassDojo website view until native screens land.
- **Self-update**: checks this repo's releases every time the app opens and offers the new version with release notes.

## Security
- You sign in on ClassDojo's own page inside the app (password, email code and 2FA all work). Your password is never stored.
- Only the session cookies are kept, encrypted with AES-256-GCM using a key held in the Android Keystore.
- The WebView's own copy of the session is wiped after sign-in. Backups are disabled.

## Install (sideload)
1. On your phone, open the latest release: https://github.com/splinteredapex/class-dojo-release/releases/latest
2. Tap the `CalmDojo-x.y.z.apk` file to download it.
3. Open it. Android will ask to allow your browser to *install unknown apps*: allow it, go back, tap **Install**.
4. Open **Calm Dojo**, sign in, allow notifications.

Future updates are offered inside the app (the first time, allow Calm Dojo to install unknown apps).

## Releasing
Every push to `main` builds a signed APK and publishes it as a release of this repo; commit subjects become the release notes.
- Add `[skip release]` to a commit message to build without publishing.
- Add `[mandatory]` to force the update (hides *Later*).
- Or run the workflow manually (Actions → *Build & release APK* → *Run workflow*) with custom notes.

Required repo secrets: `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`
(the app signing key; keep a backup, updates must be signed with the same key). Publishing uses GitHub's built-in token.
