# KMS TV (ex-Media Shield TV)

Nom affiché sur la télé : **KMS TV** (`smarttubetv/src/stshield/res/values/strings.xml`). Les fichiers gardent le nom
`mediashield_tv_*.apk` pour que les mises à jour et le raccourci is.gd/mstv185 continuent de marcher.

Appli YouTube pour Android TV / Google TV, basée sur [SmartTube](https://github.com/yuliskov/SmartTube) (licence MIT).

- **Fabrication** : `.github/workflows/mediashield-build.yml` fabrique l'appli et la publie dans la version
  [`latest`](https://github.com/vander185/SmartTube/releases/tag/latest).
- **Robot de mise à jour** : `.github/workflows/mediashield-sync.yml` récupère chaque lundi les corrections de SmartTube
  (avec 4 jours d'attente de sécurité) et relance la fabrication.
- **L'appli sur la télé** vérifie toute seule `mediashield_tv.json` et propose la mise à jour.
- **Changements par rapport à SmartTube** : uniquement le dossier `smarttubetv/src/stshield/` (nom, icônes, couleurs,
  adresse des mises à jour), quelques lignes dans `smarttubetv/build.gradle`, et ces fichiers de robot.
- **Lecteur simple, comme YouTube** : `common/.../prefs/MediaShieldPlayer.java` + quelques lignes dans `PlayerData.java`
  et `PlayerTweaksData.java`, activé par `ms_minimal_player` (`smarttubetv/src/stshield/res/values/mediashield.xml`).
  Boutons : lecture/pause, précédente, suivante, qualité, j'aime, je n'aime pas, sous-titres,
  chaîne de la vidéo, ajouter à une playlist, playlist en cours, Favoris (étoile → « À regarder plus tard » ;
  `FavoriteAction.java`, `action_favorite.png`, `values*/mediashield.xml`) ; horloge et étiquette
  de qualité gardées en haut. Appliqué une seule fois : tout reste réglable dans Réglages → Lecteur.
- **Réglages de départ KMS TV** (`common/.../misc/MediaShieldDefaults.java`, appelé dans `SplashPresenter`, une seule fois) :
  Shorts cachés partout, vidéos déjà vues cachées (Accueil, Abonnements), titres et miniatures DeArrow, démarrage sur
  les Abonnements, menu réduit (Accueil, Abonnements, Chaînes, Playlists, Historique, Réglages), image fluide (AFR).
- **Signature** : clé `signing/mediashield.jks` rangée dans le dépôt, mot de passe `mediashield-public` (aucun secret GitHub à ajouter).
  Elle est publique : n'installer l'appli que depuis la version `latest` de ce dépôt.
- **Appli téléphone KMS** : branche `mobile` (basée sur NewPipe). Son robot de mise à jour NewPipe est ici :
  `.github/workflows/mediashield-tube-sync.yml` + `.github/scripts/kms-mobile-sync.sh` (lundi et jeudi).
- **Couleurs et recherche KMS TV** (14/12/2026) : turquoise KMS à la place du rouge (badge « EN DIRECT » laissé rouge) dans
  `smarttubetv/src/stshield/res/values/` ; barre de recherche à la place de la loupe ronde (`lb_title_view.xml`,
  `NavigateTitleView`, réglage `ms_search_bar`). Sauvegardes avant ce changement : branches `sauvegarde-tv-avant-design`
  et `sauvegarde-mobile-avant-design`.
- **Contact dans « À propos »** (22/12/2026, demande d'Ahmed) : Ahmed El Farissi, www.kmsgen.com, contact@kmsgen.com (`common/.../misc/MediaShieldContact.java`).
  Sauvegarde : branche `sauvegarde-tv-2026-12-22-avant-infos`.
