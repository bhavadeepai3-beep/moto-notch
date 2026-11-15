# Moto notch

Your own Notch-Touch-style app: a touch zone over the camera notch, gestures that trigger actions,
and an expanding pill for timer, music and battery. Package `com.motonotch`, Android 12+.

## Build the APK with GitHub (no Android Studio needed)
1. Create a **private** repository on github.com.
2. Upload everything in this folder (keep the `.github/workflows/build.yml` path).
3. Open the **Actions** tab, pick **Build Moto notch APK**, press **Run workflow**.
4. When it finishes, open the run and download the **moto-notch-apk** artifact (a zip containing the APK).
5. Copy the APK to your phone and install it (allow "install unknown apps" for your file manager).

### Keep the same signing key between builds (recommended)
Without this, each build is signed with a throwaway debug key, so a new build cannot update the old one;
you would have to uninstall first. To avoid that, create a key once and save four repository secrets
(Settings > Secrets and variables > Actions): `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Ask me and I will walk you through creating the key.

## First run on the phone
1. Open **Moto notch** and tap **Enable in accessibility settings**, then turn on Moto notch.
   (Android may grey it out for sideloaded apps: Settings > Apps > Moto notch > three dots > Allow restricted settings.)
2. Go to **Notch zone calibration**, switch on the red outline, adjust until it covers the notch.
3. Go to **Gestures and actions** and assign actions. Everything starts unassigned.
4. In **Permissions and privacy**, grant only what you need (camera, microphone, calls, notification access for music).
5. The **Internet** switch is OFF by default. Turn it on only to use AI chat, and add your API key.

## What is in it
- Gestures: single, double, triple tap, long press, swipe left, swipe right (0.2 s wait only when a double or triple tap is assigned).
- Actions: media keys, show music controls, open any app, call or message a contact (system contact picker),
  calculator, quick notes, QR scanner (on-device), clipboard history (5 items, encrypted), screen and voice recorder
  (saved in the app's own folders), timer tiles (1, 5, 10, 15, 30 min), show battery, AI chat (OpenAI, Anthropic, Gemini).
- Pill: timer countdown, music controls, battery percent when you unplug the charger.
- Per-app block list, haptic buzz on trigger, light/dark/system theme.

## Things I could not test (I could not compile or run Android code in my workspace)
- The first GitHub build may report a compile error; send me the log and I will fix it.
- Starting apps and activities from the notch while another app is open depends on Android's background-launch rules.
  If a gesture does nothing, tell me which one.
- Clipboard history is best effort: Android blocks background clipboard reading on many phones.
- The pill uses a scale animation, not a true width stretch.

## Placeholders for your pending decisions
- Stopwatch with laps: not included yet.
- Extra system actions (back, home, recents, screenshot, lock, flashlight): not included yet.
- Music pill and battery pill are assignable actions (the music pill does not appear by itself).
