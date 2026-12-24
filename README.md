# AutoFill

Every detail about you, ready to fill any form - and it always asks first. A Solo Leveling "System" themed autofill vault for Android.

- Stores every detail: name (full, first, last), phone, email, school, class, birthday, home address, city, parents' names and numbers, GitHub, username, website, and any custom field you add
- Optional card & address section per profile: street, governorate/state, postal code, country, cardholder name, card number, card expiry, CVV, IBAN (kept out of the /15 count; card number, CVV and IBAN are masked)
- Pin fields to the top, reorder fields, per-field notes, search across every profile
- Several profiles (Personal, School, more) with one-tap switching, reordering, a note per profile, duplication, 12 colours and 8 icons; each profile has its own values
- Real Android AutofillService: fills other apps and browsers after you tap the suggestion - it never types anything by itself; recognises card and address autofill hints, fills split birthday day, month and year fields from a saved birthday, per-app rules and per-site rules for browser domains (ask every time / quick fill / never here), and the suggestion shows the profile name plus the card's last 4 digits when a card is saved
- Learns a new field the first time you type it: the built-in save hook and optional field learner offer to save new details, you approve or ignore
- Field classification by name, id and hint; custom fields take your own match words
- Quick copy with a recent row, search, sensitive masking, live value checks (email, phone, card number Luhn, expiry, CVV, IBAN, birthday), paste a block of Label: value lines to import details, optional fingerprint check before copying a masked value, card expiry warning (expired / this month / next month), activity log filters (all/suggested/saved/copied) with a where-AutoFill-was-offered summary by app and site, encrypted backup export/import with a 7-day backup reminder, plain CSV export/import (clearly labelled unencrypted), redacted "Ask Pally" share card as text or PNG image
- PIN + fingerprint lock, instant lock when leaving, AES-256-GCM encryption at rest with an Android Keystore key, FLAG_SECURE
- 157 hidden easter eggs with one daily hint and a log in Settings
- Phone only: no internet permission, no account, no Google Play

Package `com.ace.autofill`, Kotlin + Compose Material3, minSdk 26, targetSdk 35.
