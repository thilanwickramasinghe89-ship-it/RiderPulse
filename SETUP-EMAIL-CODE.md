> **Not used right now.** The app currently confirms email with Firebase's verification link, which needs no card. This guide is for switching to a 6-digit code later (the app screens would need a small change too).

# Switch on the 6-digit email code (one time)

The app asks every new account for a 6-digit code that is emailed to it. Firebase cannot email a numeric code by itself, so a small Cloud Function in `functions/` does it. Do these steps once.

## 1. Blaze plan (needed for Cloud Functions)

Firebase console, bottom left **Spark**, **Upgrade**, choose **Blaze** and add a card. Small apps stay inside the free quota. Set a **budget alert** (for example Rs 500) so you get an email if usage ever grows.

## 2. Firestore database

Build, **Firestore Database**, **Create database**. Location **asia-south1 (Mumbai)**. Choose **Production mode** (nobody can read it from the app, only the function can).

## 3. A Gmail address that sends the codes

Use a separate Gmail, for example `riderpulse.app@gmail.com`, not your personal one.

1. Turn on **2-Step Verification** for that Google account.
2. Open https://myaccount.google.com/apppasswords, create an app password named `RiderPulse`. You get 16 letters. Copy them.

Gmail sends up to about 500 emails a day. Later you can change to a proper sender (Brevo, Resend, your own domain) by editing `functions/index.js` settings, no app change needed.

## 4. Service account key for GitHub

1. Firebase console, gear icon, **Project settings**, **Service accounts**, **Generate new private key**. A `.json` file downloads.
2. Open https://console.cloud.google.com/iam-admin/iam (project `riderpulse-d35e8`). Find `firebase-adminsdk-...@riderpulse-d35e8.iam.gserviceaccount.com`, edit it and add these roles: **Cloud Functions Admin**, **Service Account User**, **Service Usage Admin**, **Artifact Registry Writer**, **Cloud Build Editor**.

## 5. GitHub secrets

Repository, Settings, Secrets and variables, Actions, **New repository secret**:

| Name | Value |
| --- | --- |
| `FIREBASE_SERVICE_ACCOUNT` | the whole contents of the downloaded `.json` file |
| `SMTP_USER` | the Gmail address |
| `SMTP_PASS` | the 16-letter app password |

Then delete the downloaded `.json` file from your phone. Never share it or put it in the repository.

## 6. Deploy

Actions, **Deploy email-code functions**, **Run workflow**. When it is green, install the newest APK. Create account, and the code arrives in the inbox (check spam the first time).

If the deploy fails, open the run and read the red lines at the bottom. Most problems are a missing role in step 4 or the Blaze plan not being on.
