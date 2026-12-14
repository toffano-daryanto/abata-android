# Abata for Android (native, v2 with gallery)

Abata's Android app is now native (Kotlin + Jetpack Compose) so it can work on the phone's photo gallery.
The Abata web assistant still opens in the **Abata** tab.

## Tabs
| Tab | What it does |
|---|---|
| **Abata** | Opens your Abata page on claude.ai in a Chrome tab (sign-in, connectors and mic keep working). |
| **Find** | Type what you want ("receipts from last week", "diecast photos") — Claude turns it into a search over the photo descriptions and dates. Select results → **Send…** to share to Claude, WhatsApp, email, etc. |
| **Clean up** | **Duplicates** (look-alike photos, biggest kept), **Screenshots**, **Blurry**. Select → **Trash**. Photos go to Android's trash and can be restored for 30 days. Android asks you to confirm each time. |
| **Sort** | Claude suggests an album for each described photo (Receipts, Diecast, Work…). Tick albums → **Move**. Photos move to `Pictures/<Album>/`; Android asks you to allow it. |
| **Settings** | Claude API key, model, Abata address, album categories, and **Describe recent photos with Claude**. |

## How it works
- Duplicate and blur checks run **on the phone** (no internet, no cost).
- "Describe with Claude" sends **512-px thumbnails** of photos from the last N days (default 90) to the Claude API, 8 at a time, and saves the description, search words and album on the phone (local database). Full photos never leave the phone.
- Nothing is deleted or moved without Android's own confirmation dialog.
- The API key is stored encrypted on the phone.

## Build
There's no need for Android Studio: every push to `main` builds the APK with GitHub Actions
(`.github/workflows/build.yml`) and publishes it as a new release with **Abata.apk** attached.
Open that page on the phone, download, install (allow "install unknown apps" for Chrome once).

Needs Android 11 or newer.

## Notes
- Same package name as the old wrapper (`sa.toffano.abata`). Each build is signed with a fresh debug key,
  so Android may refuse to install over the previous Abata: uninstall the old one first.
- Keep the app open while "Describe" or the first scan runs (a few minutes for thousands of photos).
- On Android 14+, if you chose "Allow limited access", Abata only sees the photos you picked. Choose "Allow all" for full gallery work.
