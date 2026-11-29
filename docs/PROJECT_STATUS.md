# État du projet Vynox

Dernière mise à jour : 2026-11-29. Commit de référence : voir `git log` ; dernière release `v1.3.3`.

## Version publiée

| Version | Contenu | Release |
|---|---|---|
| 1.3.3 (latest) | Onglet YouTube, « À suivre », plein écran, focus audio | `v1.3.3` |
| 1.3.2 | « Regarder la vidéo » sur les pistes YouTube Music | `v1.3.2` |
| 1.3.1 | Premier Vynox : cœur Rust, renommage, roumain | `v1.3.1` (prerelease) |

Toutes les APK restent sur GitHub Releases.

## Fait

- Cœur Rust `melo-core` : score de correspondance des pistes (9 tests), appelé par `TrackMatcher`.
- Renommage Melo → Vynox (nom, logos, splash, textes en/fr/ro).
- Interface traduite en roumain ; README en roumain avec galerie de captures.
- Vidéo YouTube : bouton dans le menu des pistes YouTube Music, onglet YouTube (recherche), page vidéo avec « À suivre », plein écran, rotation sans relance, mini-lecteur caché, focus audio partagé avec la musique.
- Release signée et publiée pour chaque version.
- Tests JVM : 188 passent (2026-11-29), avec le repli Kotlin pour la correspondance des pistes.

## Problèmes connus (vérifiés dans le code)

1. **Mises à jour pointées vers Melo** : corrigé dans le code le 2026-11-29 (défaut `Valen71n/vynox`). Les APK déjà publiées (1.3.1 à 1.3.3) cherchent encore chez Melo : il faut publier une 1.3.4 et que les utilisateurs l'installent une fois à la main.
2. **Statistiques envoyées à l'auteur d'origine** : `meloStatsEndpoint` par défaut `https://api.melo.aarushsagar.com/api/presence`, et `app/google-services.json` est la config Firebase de Melo. À remplacer ou désactiver (décision de l'utilisateur).
3. **CI sans Rust** : `build.yml` ne compile pas `melo-core`. Plus de crash depuis le repli Kotlin de `TrackMatcher`, mais l'APK de CI n'utilise pas le Rust. Ajouter Rust + `cargo-ndk` à la CI si on veut le même binaire qu'en release.
4. ~~README faux sur les bindings~~ : corrigé le 2026-11-29.
5. **ANR au lancement** : « Vynox isn't responding » au premier démarrage, surtout sur émulateur froid. Cause non trouvée (thread principal bloqué quelques secondes).
6. ~~Code mort `scoreKotlin()`~~ : réutilisé comme repli quand le Rust ne se charge pas (2026-11-29). Garder les deux implémentations alignées.
7. **Docs héritées non adaptées** : `docs/BUILDING.md`, `docs/UPDATES.md`, `docs/FAQ.md`, `docs/index.html` (site Pages), `CHANGELOG.md`, `design/` parlent encore de Melo et de `aarush-io/melo`. `docs/BUILDING.md` ne mentionne pas l'étape Rust.
8. **Icônes alternatives** (Ice, Amethyst, Emerald, Mono) : encore les logos Melo.
9. **Gros fichiers** : `MeloModel.kt` (~3000 lignes), `QueueBottomSheet.kt`, `CastBottomSheet.kt`, `EqualizerScreen.kt` (> 1800). Ne pas les agrandir.
10. **YouTube** : pas de pagination des résultats (~20 vidéos), pas de fil d'accueil, directs ignorés, qualité max 720p (flux muxés).

## Où reprendre

Priorité recommandée :
1. Publier la 1.3.4 pour que la correction des mises à jour arrive chez les utilisateurs (point 1).
2. Demander à l'utilisateur quoi faire des statistiques/Firebase (point 2).
3. Ajouter Rust à la CI (point 3, optionnel).
4. Diagnostiquer l'ANR (point 5) : build debug, `adb shell am start -W`, trace du thread principal.
