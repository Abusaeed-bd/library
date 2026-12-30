# My Library

A private catalogue of our family's books, with shelves, loans and a QR label for each book. The app runs in English or Bangla.

Open it: https://abusaeed-bd.github.io/library/

Android app: [download My-Library.apk](https://github.com/Abusaeed-bd/library/releases/latest/download/My-Library.apk)

- `setup/database.sql`: run once in the Supabase SQL Editor
- `config.js`: database and site addresses
- `assets/app.js`: screens and actions
- `assets/store.js`: database access
- `assets/bn.js`: Bangla text for the app
- `.github/workflows/library-keepalive.yml`: keeps the free database awake. If GitHub turns it off after 60 days without repository activity, turn it on again under Actions.
- `android/`: the native Android app (Kotlin, Jetpack Compose), with its emulator tests

Books, prices and passwords are never stored in this repository.
