# My Library

A catalogue of our family's books, with shelves, loans, a reading diary and a QR label for each book. Visitors see only what the owner makes public. The app runs in English or Bangla, in light or dark, with six colour themes.

Open it: https://abusaeed-bd.github.io/library/

Android app: [download My-Library.apk](https://github.com/Abusaeed-bd/library/releases/latest/download/My-Library.apk)

- `setup/database.sql`: run once in the Supabase SQL Editor
- `setup/upgrade-2.sql`: run once after it, for the public site, reading diary, notes, loan history and daily backup
- `config.js`: database and site addresses
- `assets/app.js`: screens and actions
- `assets/panel.js`: the owner's pages
- `assets/visitor.js`: the public site
- `assets/theme.js`: light, dark and colour themes
- `assets/store.js`: database access
- `assets/bn.js`: Bangla text for the app
- `.github/workflows/library-keepalive.yml`: keeps the free database awake and triggers its daily backup. If GitHub turns it off after 60 days without repository activity, turn it on again under Actions.
- `android/`: the native Android app (Kotlin, Jetpack Compose), with its emulator tests

Books, prices and passwords are never stored in this repository.
