# RiderPulse

Delivery tracker for riders in Sri Lanka. Native Android (Kotlin, Jetpack Compose).

## What it does

- **Today**: parcels to deliver, delivered / returned counts, cash on delivery (COD) to collect, search.
- **Add parcel**: type it in, or **scan the label** with the camera (text is read on the phone, sender and return-to blocks are ignored, every field can be corrected).
- **Parcel**: call, WhatsApp, mark Delivered / Rescheduled / Returned. The **waybill photo** is saved in its own folder for that status.
- **Waybills**: three folders (Delivered, Rescheduled, Returned), share one photo, or back up everything as a ZIP.
- **Fuel**: start and end meter reading each day. 1 L per 40 km, Rs 394 per L (change in the app). 88 km = 2.2 L = Rs 866.80.
- **Earnings**: this week's deliveries, COD collected, fuel money.
- **Profile**: optional account (email and password), support / donation card, privacy policy link.
- **Ads**: AdMob banner on Today and Earnings only. Test ids are used until you add your own (`AdIds.kt`, `AndroidManifest.xml`).

## Build the APK (GitHub does it for you)

1. Create a repository on GitHub and upload this folder.
2. Make a signing key on your computer (keep the file and password safe, back them up):

   ```
   keytool -genkeypair -v -storetype PKCS12 -keystore rider-release.p12 -alias rider -keyalg RSA -keysize 2048 -validity 10000
   ```
3. In the repository: Settings, Secrets and variables, Actions. Add two secrets:
   - `KEYSTORE_PASSWORD`: the password you typed
   - `KEYSTORE_BASE64`: the output of `base64 -w0 rider-release.p12`
4. Push to `main`. The **Build APK** workflow runs and publishes `RiderPulse-<version>.apk` under Releases.

Without the secrets the APK is still built, signed with a debug key. Fine for testing, but you cannot update an installed app with a differently signed one, so add the secrets before sharing the app.

Never commit the `.p12` file or the passwords. `.gitignore` already blocks `*.p12`.

## Turn on accounts (optional, Firebase)

The app works fully without accounts. To switch them on:

1. Go to https://console.firebase.google.com, create a project, then add an **Android app** with package name `lk.riderpulse.app`.
2. Download `google-services.json`.
3. In the Firebase console: Build, Authentication, Get started, enable **Email/Password**.
4. In this repository: Settings, Secrets and variables, Actions, add a secret named `GOOGLE_SERVICES_JSON` and paste the whole contents of `google-services.json`.
5. Push any change (or run the workflow again). The new APK has working sign in and sign up in the Profile tab.

Accounts only store the email and sign-in. Cloud backup and company linking are not built yet.

## Donations

Open `app/src/main/res/values/strings.xml` and fill `donation_info` with your bank details or LankaQR text. It then shows under Profile, Support RiderPulse. Empty means hidden.

## Before real release

- Replace the test AdMob ids (`AdIds.kt` and the `APPLICATION_ID` in `AndroidManifest.xml`) with your own.
- Check the privacy policy requirement if you publish on Google Play (the app uses the camera, stores data on the phone, and shows ads).
