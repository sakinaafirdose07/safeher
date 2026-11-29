# SafeHer Firebase Setup Guide

## 1. Approved Technology Stack
- Language: Java
- UI: Programmatic Android Views in Java (preserving generated baseline project XML resources)
- Authentication: Firebase Authentication (Email/Password)
- Database: Firebase Cloud Firestore

## 2. How to Create and Connect Your Firebase Project
1. Go to the [Firebase Console](https://console.firebase.google.com/) and create a project (e.g., `SafeHer`).
2. Add an Android app with package name `com.example.safeher`.
3. Download `google-services.json` and place it at:
   `app/google-services.json`
4. In Firebase Console -> **Authentication** -> **Sign-in method**, enable **Email/Password**.
5. In Firebase Console -> **Firestore Database**, create the database in production mode.
6. In **Firestore Database -> Rules**, paste the contents of `firestore.rules` and click **Publish**.
7. Sync Gradle and run the app in Android Studio.

> Note: `app/build.gradle.kts` checks for `app/google-services.json` before applying `com.google.gms.google-services` so the project compiles cleanly before credentials are added. Until `google-services.json` is present, the app displays a clear setup banner and guards Firebase calls cleanly without replacing Firebase with any other database.

## 3. Firestore Data Structure
```text
users/
  {uid}/
    uid: string
    fullName: string
    email: string
    phoneNumber: string
    createdAt: number (epoch millis)
    updatedAt: number (epoch millis)
    emergency_contacts/
      {contactId}/
        id: string
        userId: string
        name: string
        phoneNumber: string
        createdAt: number (epoch millis)
        updatedAt: number (epoch millis)
```
