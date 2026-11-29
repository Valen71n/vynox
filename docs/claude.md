# Vynox — référentiel de travail pour Claude

Ce fichier est la référence permanente pour toute session de développement sur Vynox.
Il décrit l'état **réel** du code. S'il contredit le code, le code a raison : corrige ce fichier.

Fichiers liés :
- `docs/PROJECT_STATUS.md` : état courant, tâches ouvertes, où reprendre.
- `AGENTS.md` : contraintes techniques héritées de Melo (moteur audio, protocoles Spotify).
- `docs/BUILDING.md`, `docs/UPDATES.md`, `protocol/` : détails de build, mises à jour, protocoles.

## 1. Démarrage de session (obligatoire)

1. Lire ce fichier, puis `docs/PROJECT_STATUS.md`.
2. `git status` et `git log --oneline -10` : changements non commités, commits depuis la dernière session.
3. Comparer l'état Git avec la section « Où reprendre » de `PROJECT_STATUS.md`.
4. Vérifier dans le code toute information de ce fichier avant de s'en servir pour décider.
5. Signaler à l'utilisateur toute divergence entre code et documentation, puis la corriger.

## 2. Le projet

Vynox est un fork de [aarush-io/melo](https://github.com/aarush-io/melo) (GPL-3.0) : lecteur Android
qui réunit Spotify (métadonnées), YouTube Music (audio), les fichiers locaux, et un onglet vidéo YouTube.

- Dépôt : `github.com/Valen71n/vynox`, branche `main`. Dossier local : `C:\Users\gavri\Desktop\WMusic\melo-src`.
- Identifiant Android : `in.melo` (hérité, à ne pas changer : changer l'ID casse les mises à jour des installations existantes).
- Package Kotlin : `in.melo` (hérité). Le nom visible est « Vynox ».
- Langues de l'interface : anglais (défaut), français, roumain (`res/values`, `values-fr`, `values-ro`).
- README en roumain. Code, commentaires et messages de commit techniques : anglais pour le code, français accepté pour les commits.

## 3. Pile technique (vérifiée dans `app/build.gradle.kts`)

| Domaine | Choix |
|---|---|
| Langage UI | Kotlin 2.3, Jetpack Compose (Material 3) |
| Build | Gradle 9.5, AGP 9.2, `compileSdk 37`, `minSdk 26`, `targetSdk 36`, JDK 21 |
| Lecture | Media3 / ExoPlayer 1.11.1 (`exoplayer`, `session`, `datasource-okhttp`, `ui`, `transformer`) |
| Réseau | OkHttp 4.12, Ktor |
| Images | Coil (`coil.compose.AsyncImage`) |
| Analytics | Firebase Analytics (actif seulement si `app/google-services.json` existe) |
| Cœur natif | Rust (`rust/melo-core`), exposé via UniFFI 0.29 + JNA 5.17 |

### Rust (`rust/`)
- Workspace `rust/Cargo.toml`, crate `melo-core` (cdylib + lib), toolchain `stable-x86_64-pc-windows-gnu`.
- Contenu actuel : `matching.rs` (score de correspondance Spotify → YouTube Music), 9 tests.
- Appelé depuis `data/youtube/TrackMatcher.kt` : `score()` délègue à Rust ; si la bibliothèque native ne se charge pas (`LinkageError` : tests JVM, build sans cargo-ndk), il bascule sur `scoreKotlin()`, portage des mêmes règles. Toute règle changée dans `matching.rs` doit l'être aussi dans `scoreKotlin()`.
- Bindings Kotlin générés : `app/src/main/java/uniffi/melo_core/melo_core.kt` (**commité**).
- Bibliothèques natives `app/src/main/jniLibs/*/libmelo_core.so` : **non commitées** (`*.so` ignoré). Sans elles, l'app marche avec le repli Kotlin.

Commandes :
```powershell
cd rust; cargo test -p melo-core; cd ..
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o app/src/main/jniLibs build --release -p melo-core --manifest-path rust/Cargo.toml
```
Après un changement d'API Rust, régénérer les bindings (`uniffi-bindgen generate --library <lib hôte> --language kotlin`) et les commiter.

## 4. Architecture Android (`app/src/main/java/in/melo/`)

| Dossier | Rôle |
|---|---|
| `MeloModel.kt` | État global de l'app (AndroidViewModel, ~3000 lignes) : bibliothèque, comptes, recherche, actions. |
| `data/` | Accès aux services : Spotify (`Spotify*.kt`, protocoles natifs), `youtube/` (YouTube Music + YouTube web), `addons/`, `discord/`, `preferences/`, stockage local. |
| `playback/` | Service Media3 (`MeloPlaybackService`), `SpotifyPlayer` (file d'attente), sources de données (`YouTubeDataSource`, `RangedHttpDataSource`, `AddonMediaSource`), cache, téléchargements, égaliseur. |
| `presentation/` | Compose : `MeloMain.kt` (racine, barre d'onglets, mini-lecteur), `navigation/` (routes), `screens/`, `components/`, `viewmodel/PlayerViewModel.kt`. |
| `ui/` | Thème, couleurs, style « glass ». |
| `update/` | Mises à jour depuis les releases GitHub de `Valen71n/vynox` (défaut de `meloUpdateRepository` dans `app/build.gradle.kts`), APK attendue `Vynox-vX.Y.Z.apk`. |
| `utils/` | Outils divers. |

### Navigation
- Routes : `presentation/navigation/Screen.kt`. Graphe : `AppNavigation.kt`.
- Onglets du bas : liste `commonNavItems` dans `MeloMain.kt` + `MainRootRoutes.kt` (index des onglets). Un nouvel onglet doit être ajouté aux deux.
- Les écrans sans barre d'onglets sont listés dans `routesWithHiddenNavigationBar` (`MeloMain.kt`).
- Navigation déclenchée depuis le lecteur : `SharedFlow` dans `PlayerViewModel` (ex. `videoNavigationRequests`) collecté dans `MeloMain.kt`.

### Audio
- Spotify fournit seulement les métadonnées. Toute piste Spotify est lue via sa correspondance YouTube Music (`ytm://match/…`, résolue par `TrackMatcher`). Voir `AGENTS.md` : ne pas réintroduire de moteur Spotify natif.
- Le CDN YouTube refuse ou ralentit les requêtes sans plage : toujours lire par plages bornées (~900 Ko), comme `YouTubeDataSource` et `RangedHttpDataSource`.

### YouTube (vidéo)
- `data/youtube/YouTubeMusic.kt` : InnerTube anonyme. `stream()` = audio, `video()` = flux muxé (itag 22/18, `YouTubeVideo.kt`). `video()` vérifie que le lien répond (1 octet) et passe au client suivant si refusé ; essaie d'abord le dernier client qui a marché.
- `data/youtube/YouTubeWeb.kt` : `search()` et `watch()` sur `www.youtube.com/youtubei/v1` (parse `videoRenderer` et `lockupViewModel`). Pas de fil d'accueil anonyme (YouTube renvoie vide).
- `presentation/screens/YouTubeScreen.kt` : onglet YouTube. `YouTubeVideoScreen.kt` : lecteur (ExoPlayer + `PlayerView`), titre, « À suivre », plein écran, focus audio.
- `MainActivity` déclare `configChanges=orientation|screenSize|…` : la rotation ne recrée pas l'activité.

## 5. Conventions

- Suivre le style du fichier modifié. Pas d'abstraction nouvelle sans besoin réel.
- Texte visible : toujours une ressource `strings.xml`, dans les **trois** langues (`values`, `values-fr`, `values-ro`).
- Icônes : `presentation/icons/MeloIcons.kt` (SF Symbols) ou vecteurs `res/drawable`.
- Appels réseau bloquants : uniquement sur `Dispatchers.IO`.
- Commentaires : expliquer le « pourquoi » en une ligne, en anglais.
- Nouvelle logique non triviale : un test JVM dans `app/src/test/java/in/melo/…` ou un test Rust.
- Fichiers > 500 lignes : ne pas les agrandir sans raison ; extraire dans un fichier voisin quand on y ajoute une fonctionnalité.

## 6. Build, tests, vérification

```powershell
.\gradlew.bat :app:assembleDebug                 # compile
.\gradlew.bat :app:testDebugUnitTest             # tests JVM
.\gradlew.bat :app:lintDebug                     # lint
bash scripts/check-ui-tokens.sh                  # jetons UI partagés (aussi en CI)
```
- La CI (`.github/workflows/build.yml`) lance assemble + tests + lint, **sans** compiler le Rust (l'APK de CI utilise donc le repli Kotlin).
- Les tests JVM tournent toujours avec le repli Kotlin (JNA n'a pas de bibliothèque desktop) ; les règles Rust sont couvertes par `cargo test -p melo-core`.
- Test manuel : émulateur `melo_api36` (`C:\Android\sdk`), `adb install -r app\build\outputs\apk\debug\app-debug.apk`.
- Captures d'écran : `adb shell screencap -p /sdcard/s.png` puis `adb pull` (jamais `adb exec-out … >` sous PowerShell : PNG corrompu). Les ranger dans `docs/screenshots/` et les ajouter à la galerie du README.
- Ne jamais annoncer un test réussi sans l'avoir exécuté.

## 7. Release

1. Incrémenter `versionCode` et `versionName` dans `app/build.gradle.kts`.
2. `.\gradlew.bat :app:assembleRelease` puis `.\scripts\package-release.ps1 -Version X.Y.Z` → `dist/Vynox-vX.Y.Z.apk` + `.sha256`.
3. Tester l'APK release sur l'émulateur (R8 peut casser du code qui marche en debug).
4. Commit, push, puis release GitHub `vX.Y.Z` marquée « latest », avec l'APK et le `.sha256`.
5. **Ne jamais supprimer une ancienne release.** Ajouter une ligne au tableau « Descărcare » du README.
- Clé de signature : `.signing/` (ignoré par Git, à sauvegarder hors du projet). Ne jamais la commiter.
- Publier (push, release) seulement avec l'accord de l'utilisateur.

## 8. Sécurité et données

- Ne jamais commiter : `.signing/`, `local.properties`, jetons, mots de passe.
- `app/google-services.json` est commité : c'est la config Firebase du projet **d'origine** (Melo). Voir `PROJECT_STATUS.md`.
- Les services Spotify et YouTube ne sont pas des API publiques : protocole susceptible de changer, usage potentiellement contraire à leurs conditions. Le README le dit ; ne pas le retirer.
- Garder la mention du projet d'origine (licence GPL-3.0) dans le README.

## 9. Priorités

1. Fiabilité et stabilité. 2. Cohérence architecturale. 3. Sécurité. 4. Maintenabilité.
5. Performance. 6. Simplicité. 7. Facilité de travail pour une IA.
Pas de refactoring massif sans nécessité et sans accord.

## 10. Fin de session (obligatoire)

1. Relire le diff (`git diff`, `git status`).
2. Mettre à jour la doc touchée par le changement (README, ce fichier, `AGENTS.md`, `docs/*.md`).
3. Mettre à jour `docs/PROJECT_STATUS.md` : fait, reste à faire, problèmes connus, où reprendre.
4. Aucune information importante ne doit rester seulement dans la conversation.
