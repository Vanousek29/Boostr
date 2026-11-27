# Boostr

Android ekvalizér a volume booster pro Spotify a další hudební appky (inspirace: Wavelet).
Kotlin + Jetpack Compose, minimálně Android 9 (API 28).

## Stažení

Každý push do `main` automaticky sestaví APK:
**https://github.com/Vanousek29/Boostr/releases/download/latest/Boostr.apk**

Otevři odkaz v mobilu a nainstaluj (povol instalaci z neznámých zdrojů).
Nové verze se instalují přes starou, není potřeba odinstalovat.

## Stav

- [x] Krok 1 – UI podle designu, navigace, foreground service s notifikací
- [x] Krok 2 – napojení na Spotify session, EQ + boost + limiter (DynamicsProcessing)
- [ ] Krok 3 – ukládání presetů a nastavení
- [ ] Krok 4 – efekty, Quick Settings dlaždice
- [ ] Krok 5 – auto-switch podle sluchátek, globální režim, onboarding

## Poznámka

`app/debug.keystore` je v repu schválně, aby měly všechny buildy stejný podpis.
Je to jen debug klíč, pro vydání na Google Play by se použil jiný.
