# Vynox

Player muzical pentru Android: Spotify, YouTube Music și muzica de pe telefon, într-o singură aplicație.

> [!IMPORTANT]
> Vynox este un proiect independent. Nu este afiliat, aprobat sau legat de Spotify, YouTube sau Google.

Vynox este un fork al proiectului [Melo](https://github.com/aarush-io/melo) (GPL-3.0). Nucleul de logică este rescris în Rust, iar interfața rămâne în Kotlin și Jetpack Compose.

## Capturi de ecran

<p align="center">
  <img src="docs/screenshots/login.png" width="200" alt="Ecran de conectare" />
  <img src="docs/screenshots/home.png" width="200" alt="Acasă" />
  <img src="docs/screenshots/explore.png" width="200" alt="Explorează" />
  <img src="docs/screenshots/search.png" width="200" alt="Căutare" />
</p>
<p align="center">
  <img src="docs/screenshots/search-results.png" width="200" alt="Rezultatele căutării" />
  <img src="docs/screenshots/now-playing.png" width="200" alt="Player" />
  <img src="docs/screenshots/library.png" width="200" alt="Bibliotecă" />
  <img src="docs/screenshots/podcasts.png" width="200" alt="Podcasturi" />
</p>
<p align="center">
  <img src="docs/screenshots/account.png" width="200" alt="Cont" />
  <img src="docs/screenshots/video-button.png" width="200" alt="Butonul Vizionează videoclipul" />
  <img src="docs/screenshots/video.png" width="200" alt="Player video YouTube" />
</p>
<p align="center">
  <img src="docs/screenshots/youtube-tab.png" width="200" alt="Fila YouTube" />
  <img src="docs/screenshots/youtube-watch.png" width="200" alt="Videoclip cu sugestii „Urmează”" />
</p>
<p align="center">
  <img src="docs/screenshots/youtube-fullscreen.png" width="600" alt="Videoclip pe tot ecranul" />
</p>

## Funcții

- **Acasă**: Speed Dial cu piesele, albumele și listele fixate, mixuri, „Am noroc”, explorare și podcasturi.
- **Bibliotecă și căutare**: Spotify, YouTube Music și fișierele de pe telefon, împreună. Căutare globală sau pe o singură sursă.
- **Player**: culori extrase din copertă, versuri sincronizate cu cuvinte evidențiate, partajarea versurilor, coadă reordonabilă, minuterie de somn.
- **Calitate**: Scăzută, Normală, Înaltă sau Fără pierderi, separat pentru Wi‑Fi și date mobile.
- **Fila YouTube**: căutare în tot YouTube, nu doar în muzică. Un videoclip se deschide cu titlul, canalul și lista „Urmează”, din care poți trece la următorul. Ecran complet cu butonul playerului sau rotind telefonul, fără ca videoclipul să se reia. Bara de muzică dispare cât timp privești, iar muzica și videoclipul se opresc unul pe altul.
- **Videoclipuri YouTube**: „Vizionează videoclipul” în meniul unei piese YouTube Music deschide clipul (720p sau 360p). Muzica se oprește cât timp rulează videoclipul.
- **Descărcări** și mod offline.
- **Personalizare**: pictograme de aplicație, stil Liquid Glass, egalizator, normalizarea volumului, gesturi și Discord Rich Presence.
- **Română și engleză** în interfață.

## Descărcare

Ultima versiune: [Vynox-v1.3.3.apk](https://github.com/Valen71n/vynox/releases/latest/download/Vynox-v1.3.3.apk). Versiunile anterioare rămân disponibile:

| Versiune | Noutăți | APK |
|---|---|---|
| 1.3.3 | Fila YouTube: căutare în tot YouTube, lista „Urmează”, ecran complet | [Vynox-v1.3.3.apk](https://github.com/Valen71n/vynox/releases/download/v1.3.3/Vynox-v1.3.3.apk) |
| 1.3.2 | „Vizionează videoclipul” pentru piesele YouTube Music | [Vynox-v1.3.2.apk](https://github.com/Valen71n/vynox/releases/download/v1.3.2/Vynox-v1.3.2.apk) |
| 1.3.1 | Prima versiune Vynox: nucleu Rust, interfață în română | [Vynox-v1.3.1.apk](https://github.com/Valen71n/vynox/releases/download/v1.3.1/Vynox-v1.3.1.apk) |

Toate versiunile: [Releases](https://github.com/Valen71n/vynox/releases).

## Stare

Proiect în lucru. Nucleul Rust acoperă potrivirea pieselor (`melo-core`). Restul logicii (clienții Spotify și YouTube, persistența, descărcările) rămâne în Kotlin și urmează să fie mutat treptat.

## Compilare

Cerințe: JDK 21, Android SDK (platforma 37, build-tools 36), NDK 28, Rust stable și `cargo-ndk`.

```powershell
cd rust
cargo test -p melo-core
cd ..
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --release -p melo-core --manifest-path rust/Cargo.toml
.\gradlew.bat :app:assembleDebug
```

Bibliotecile `.so` nu sunt în repo: construiește-le local cu comenzile de mai sus, altfel aplicația se oprește la potrivirea pieselor. Bindingurile Kotlin generate (`app/src/main/java/uniffi/melo_core/`) sunt în repo; după o schimbare a API-ului Rust, regenerează-le cu `uniffi-bindgen generate` pe biblioteca `melo_core` compilată pentru gazdă.

Pentru un APK semnat de lansare, creează cheia cu `scripts/create-signing-key.ps1`. Cheia și fișierul ei de proprietăți rămân în `.signing/`, care nu se urcă în git.

## Licență

GPL-3.0, ca proiectul original. Vezi [LICENSE](LICENSE).

## Credite
- Clienții YouTube Music și Spotify sunt portați din proiectele menționate în fișierele lor sursă.

Serviciile Spotify și YouTube nu sunt API-uri publice pentru aplicații de terță parte. Pot schimba protocolul fără avertisment, iar utilizarea lor poate încălca termenii acestor servicii.
