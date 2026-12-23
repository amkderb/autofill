# AutoFill

Every detail about you, ready to fill any form - and it always asks first. A Solo Leveling "System" themed autofill vault for Android.

- Stores every detail: name (full, first, last), phone, email, school, class, birthday, home address, city, parents' names and numbers, GitHub, username, website, and any custom field you add
- Several profiles (Personal, School, more) with one-tap switching; each profile has its own values
- Real Android AutofillService: fills other apps and browsers after you tap the suggestion - it never types anything by itself
- Learns a new field the first time you type it: the built-in save hook and optional field learner offer to save new details, you approve or ignore
- Field classification by name, id and hint; custom fields take your own match words
- Quick copy, search, sensitive masking, encrypted backup export/import, redacted "Ask Pally" share card
- PIN + fingerprint lock, instant lock when leaving, AES-256-GCM encryption at rest with an Android Keystore key, FLAG_SECURE
- 139 hidden easter eggs with one daily hint and a log in Settings
- Phone only: no internet permission, no account, no Google Play

Package `com.ace.autofill`, Kotlin + Compose Material3, minSdk 26, targetSdk 35.
