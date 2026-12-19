# RiderPulse privacy policy

Last updated: 19 December 2026

RiderPulse is a delivery tracker for riders. This page explains what the app does with your information.

## Stored on your phone only

- Parcel details you enter or scan (order ID, customer name, phone number, address, cash on delivery amount, status, notes).
- Waybill photos you take. They are saved in the app's folder on your phone.
- Your daily meter readings and fuel settings.

This data is **not sent to us or to anyone else**. If you uninstall the app, it is removed. You can back up waybill photos yourself as a ZIP and share it where you choose.

## Camera and label scanning

The app uses your phone's camera app to take photos. Label text is read **on your phone** with Google ML Kit text recognition. The photo is not uploaded for this.

## Ads

The free version shows ads from Google AdMob. AdMob may collect your device's advertising ID and general usage data to show ads. See Google's policy: https://policies.google.com/privacy. You can reset or turn off ad personalisation in your phone's Google settings.

## Account

You sign in with an email address and a password. The app uses Google Firebase Authentication to store your email and a password hash.

To confirm your email we send a 6-digit code. A Firebase Cloud Function creates the code, emails it to you, and keeps only a salted hash of it together with its expiry time. This temporary record is deleted when you enter the right code, and it expires after 10 minutes.

You can delete your account at any time in **Settings, Delete account**. This removes your sign-in. Parcels and photos stored on your phone are not touched.

## What we do not do

We do not sell your information. We do not collect your location.

## Your customers' details

Parcel details include other people's names, phone numbers and addresses. Use them only for delivering their parcels.

## Contact

Questions or deletion requests: open an issue at https://github.com/thilanwickramasinghe89-ship-it/RiderPulse/issues
