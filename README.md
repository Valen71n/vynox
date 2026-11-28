# Vynox

Player muzical pentru Android: Spotify, YouTube Music și muzica de pe telefon, într-o singură aplicație.

> [!IMPORTANT]
> Vynox este un proiect independent. Nu este afiliat, aprobat sau legat de Spotify, YouTube sau Google.

Vynox este un fork al proiectului [Melo](https://github.com/aarush-io/melo) (GPL-3.0). Nucleul de logică este rescris în Rust, iar interfața rămâne în Kotlin și Jetpack Compose.

## Captură de ecran

<p align="center">
  <img src="docs/screenshots/login.png" width="300" alt="Vynox: ecran de conectare în română" />
  <img src="docs/screenshots/home.png" width="300" alt="Vynox: ecranul de start" />
</p>

## Funcții

- **Acasă**: Speed Dial cu piesele, albumele și listele fixate, mixuri, „Am noroc”, explorare și podcasturi.
- **Bibliotecă și căutare**: Spotify, YouTube Music și fișierele de pe telefon, împreună. Căutare globală sau pe o singură sursă.
- **Player**: culori extrase din copertă, versuri sincronizate cu cuvinte evidențiate, partajarea versurilor, coadă reordonabilă, minuterie de somn.
- **Calitate**: Scăzută, Normală, Înaltă sau Fără pierderi, separat pentru Wi‑Fi și date mobile.
- **Descărcări** și mod offline.
- **Personalizare**: pictograme de aplicație, stil Liquid Glass, egalizator, normalizarea volumului, gesturi și Discord Rich Presence.
- **Română și engleză** în interfață.

## Stare

Proiect în lucru. Nucleul Rust acoperă potrivirea pieselor (`melo-core`). Restul logicii (clienții Spotify și YouTube, persistența, descărcările) rămâne în Kotlin și urmează să fie mutat treptat.

Lectura unui player video YouTube nu este încă implementată. Vynox redă audio prin ExoPlayer.

## Compilare

Cerințe: JDK 21, Android SDK (platforma 37, build-tools 36), NDK 28, Rust stable și `cargo-ndk`.

```powershell
cd rust
cargo test -p melo-core
cd ..
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --release -p melo-core --manifest-path rust/Cargo.toml
.\gradlew.bat :app:assembleDebug
```

Bibliotecile `.so` și bindingurile Kotlin generate nu sunt în repo. Trebuie construite local, cu comenzile de mai sus. Pentru bindingurile UniFFI, rulează `uniffi-bindgen generate` pe biblioteca `melo_core` compilată pentru gazdă.

Pentru un APK semnat de lansare, creează cheia cu `scripts/create-signing-key.ps1`. Cheia și fișierul ei de proprietăți rămân în `.signing/`, care nu se urcă în git.

## Licență

GPL-3.0, ca proiectul original. Vezi [LICENSE](LICENSE).

## Credite

- [aarush-io/melo](https://github.com/aarush-io/melo): proiectul de bază.
- Clienții YouTube Music și Spotify sunt portați din proiectele menționate în fișierele lor sursă.

Serviciile Spotify și YouTube nu sunt API-uri publice pentru aplicații de terță parte. Pot schimba protocolul fără avertisment, iar utilizarea lor poate încălca termenii acestor servicii.
