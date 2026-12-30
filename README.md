# Piraten Schatkaart (Android / Kotlin)

Een native Android-app in Kotlin waarmee je een NFC-tag kunt scannen om de locatie als **rood kruis (X)** op een piraten schatkaart te zetten.
Er is **geen live locatie**: de kaart toont alleen:
1. Het **rode kruis (X)** waar de NFC-tag is gescand.
2. Een **blauwe stip (START)** op het moment dat je op **Start Treasure Hunt** drukt.

## APK bouwen met GitHub Actions
1. Pak deze ZIP uit en push de inhoud naar een GitHub repository.
2. Ga op GitHub naar het tabblad **Actions**.
3. De workflow **Build Android APK** draait automatisch bij een push naar `main` of `master` (of handmatig via *Run workflow*).
4. Download na afloop de artifact **PirateTreasureMap-debug-apk** en installeer `app-debug.apk` op je Android-telefoon.
