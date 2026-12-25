# KMS (téléphone et tablette, ex-Media Shield Tube)

Nom affiché : **KMS** ; icône : logo rond des enfants (`outils/logo_kms_mobile.py`). Les fichiers gardent le nom
`mediashield_tube.apk` pour que les mises à jour continuent de marcher.

Appli YouTube sans publicité pour Android (téléphone et tablette), basée sur [NewPipe](https://github.com/TeamNewPipe/NewPipe) 0.29.3,
logiciel libre sous licence GPLv3. Cette branche contient le code source complet, comme le demande la licence.

- **Fabrication** : `.github/workflows/mediashield-tube.yml` fabrique l'appli et la publie dans la version
  [`mobile-latest`](https://github.com/vander185/SmartTube/releases/tag/mobile-latest).
- **Mises à jour** : l'appli lit `mediashield_tube.json` et prévient quand une nouvelle version est disponible.
- **Robot de mise à jour NewPipe** : `.github/workflows/mediashield-tube-sync.yml` (dans la branche `master`, lundi et jeudi).
  Il compare `outils/newpipe_base.txt` (version de NewPipe utilisée) à la dernière version publiée de NewPipe ; si elle est
  plus récente (et sortie depuis au moins 4 jours), il refait les changements KMS par-dessus, pousse sur `mobile` et
  relance la fabrication. En cas de conflit, il s'arrête sans rien changer.
- **Changements par rapport à NewPipe** : nom et identifiant (`com.mediashield.tube`), icône Media Shield, thème noir #0F0F0F,
  barre du haut sombre, vue en cartes, onglets en bas, adresse des mises à jour, signature
  (`signing/mediashield.jks`, mot de passe `mediashield-public`).
- **Onglet « En direct »** : n'affiche que les directs des chaînes suivies (directs du moment repérés sur la page
  publique YouTube + directs trouvés à la dernière mise à jour des abonnements) ;
  `fragments/list/kiosk/KioskFragment.java`, partie « KMS ». Les autres onglets de découverte ne sont pas filtrés.
- Appli TV : voir la branche `master` (Media Shield TV).
- **Couleurs KMS** (14/12/2026) : bleu nuit + turquoise, les mêmes que KMS TV (`app/src/main/res/values/kms_colors.xml`) ;
  barre de lecture, barre « déjà vu » et onglet ouvert en turquoise.
- **Barre de recherche** en haut (au lieu de la loupe) : `layout/kms_toolbar_search.xml`, branchée dans `MainFragment`.
- **Toucher sur la vidéo** (14/12/2026, choix d'Ahmed) : un toucher n'importe où sur la vidéo = lecture / pause
  (`MainPlayerGestureListener.kt`, `onSingleTapPlayPause`). Le double toucher avance / recule toujours.
- **Ouverture sur « Nouveautés »** (14/12/2026) : l'appli démarre sur les vidéos des chaînes suivies au lieu de « En direct »
  (`TabsJsonHelper` : ordre par défaut ; `TabsManager` : une seule fois, « Nouveautés » passe en premier dans les onglets
  déjà enregistrés). « Nouveautés » se met à jour tout seul à l'ouverture s'il date de plus de 30 min (`FeedFragment`).
- **Bouton « Vérifier les mises à jour »** (14/12/2026) : affiche toujours un message (à jour + version installée,
  nouvelle version trouvée, ou vérification impossible) et, s'il y a une nouvelle version, lance son téléchargement
  directement au lieu de compter seulement sur la notification (`NewVersionWorker.kt`).
- **Reels + menu horizontal** (22/12/2026, demande d'Ahmed) : en haut de « Nouveautés », un menu horizontal de filtres
  comme YouTube (Tous, Reels, Vidéos, En direct, Non regardées ; Musique / Jeux vidéo / Actualités / Sport / Cuisine
  ouvrent une recherche) et une rangée « Reels » (Shorts des 14 chaînes suivies les plus récentes, lecture à la suite ;
  le filtre « Reels » les montre en grille). `local/feed/KmsReels.kt`, partie « KMS » de `FeedFragment.kt`,
  `layout/kms_reels_shelf.xml`, `layout/kms_reel_item.xml`. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22`.
- **Vidéos similaires sous la vidéo** (22/12/2026) : la page d'une vidéo s'ouvre toujours sur l'onglet des vidéos
  similaires (premier onglet, avant les commentaires), comme YouTube (`VideoDetailFragment.initTabs`, partie « KMS »).
- **Nouveau logo** (22/12/2026) : le logo rond KMS TV (pastille play rouge) sur fond transparent
  (`outils/logo_kms_tv_rond.png`, icônes fabriquées par `outils/logo_kms_mobile_png.py`) ; fond de l'icône adaptative
  transparent (`kms_icon_bg`), la couleur des notifications reste bleu nuit.
- **Icône sur fond bleu nuit** (22/12/2026, choix d'Ahmed) : Android peint du noir derrière une icône adaptative
  transparente, donc le fond est maintenant une image pleine (`ic_launcher_background`), fabriquée par
  `outils/icones_fond_bleu.py`. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-fond-bleu`.
- **Reels en plein écran** (22/12/2026, demande d'Ahmed) : un Reel (rangée « Reels », ou vidéo verticale de 3 min maximum)
  passe tout seul en plein écran dès qu'il est lu, et le suivant aussi ; Retour revient directement à la liste
  (`VideoDetailFragment.kmsReelFullscreenIfNeeded`, `KmsReelsLoader.isReel`). Sauvegarde d'avant : branche
  `sauvegarde-mobile-2026-12-22-avant-reels-plein-ecran`.
- **Téléchargement** (22/12/2026, demande d'Ahmed) : bouton « Télécharger » dans le lecteur, donc aussi en plein écran et
  dans les Reels (`kmsDownloadButton`, `MainPlayerUi.kmsOpenDownloadDialog`) ; bouton « Téléchargées » dans le menu
  horizontal, qui ouvre la liste des téléchargements (`FeedFragment.kmsSetupChips`). Sauvegarde d'avant : branche
  `sauvegarde-mobile-2026-12-22-avant-telechargement`.
- **Enregistrer (signet)** (22/12/2026, demande d'Ahmed) : bouton signet dans le lecteur ; sur les Reels en plein écran,
  « Télécharger » et « Enregistrer » sont à droite, toujours visibles (`kmsReelActions`). Les vidéos vont dans une liste
  de lecture « Enregistrées » (`local/playlist/KmsSaved.kt`), ouverte par le bouton « Enregistrées » du menu horizontal.
  Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-enregistrer`.
- **Personnaliser** (22/12/2026, demande d'Ahmed) : Paramètres → « Personnaliser » (aussi au bout du menu horizontal).
  Couleurs : `util/KmsTheme.kt` pose un style (`values/kms_themes.xml`) par-dessus le thème ; ne pas utiliser
  `@color/kms_accent` directement dans l'interface mais `?attr/kmsAccent`, `?attr/kmsSurface`, `?attr/kmsChip`.
  Menu horizontal : `local/feed/KmsMenu.kt`, éditeur `settings/KmsMenuFragment.kt`. Sauvegarde d'avant : branche
  `sauvegarde-mobile-2026-12-22-avant-personnaliser`.
  Couleurs rendues vives le 22/12/2026 (demande d’Ahmed) ; avant : `sauvegarde-mobile-2026-12-22-avant-couleurs-vives`.
- **Suggestions + Reels plus grands** (22/12/2026, demande d'Ahmed) : dans « Tous », une vidéo d'une chaîne non suivie
  toutes les 6 vidéos environ, marquée « Suggestion » (`local/feed/KmsSuggestions.kt` : vidéos similaires de 5 vidéos de
  l'historique, renouvelées toutes les heures) ; se coupe dans Paramètres → Personnaliser → Accueil. Vignettes des Reels
  passées de 150 à 184 dp. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-suggestions`.
- **Vidéos KMS** (22/12/2026, demande d'Ahmed) : les téléchargements ont leur page (`download/KmsDownloadsActivity.kt`), avec sa
  propre icône dans les applis du téléphone et un widget (`KmsDownloadsWidget.kt`), proposé une fois à l'ouverture de KMS.
  Catégories, tri et chaîne : `KmsDownloads.kt` (préférences `kms_downloads`) ; une vidéo est classée toute seule si YouTube
  donne un sujet clair. L'ancienne page (`DownloadActivity`) sert pour les téléchargements en cours. Icône :
  `outils/icone_videos_kms.py`. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-videos-telechargees`.
- **Logo en haut** (22/12/2026, demande d'Ahmed) : sur l'accueil, le logo rond est entre le bouton menu et la barre de recherche,
  qui prend toute la place restante (`layout/kms_toolbar_search.xml`, `MainFragment.kmsFillToolbar`). Sauvegarde d'avant :
  branche `sauvegarde-mobile-2026-12-22-avant-logo-en-haut`.
- **Message « Désolé, quelque chose s'est mal passé » sur l'accueil** (22/12/2026) : YouTube a changé l'affichage du nombre de vues
  des Shorts, l'extracteur signalait une erreur par Short et toutes les chaînes étaient comptées « pas chargées ». Une chaîne
  dont les vidéos sont arrivées n'est plus en échec (`FeedLoadManager`). L'icône Reels suit la couleur choisie.
  Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-erreur-flux`.
- **Nouveau nom : KMS Tube** (22/12/2026, demande d'Ahmed) : l'appli téléphone s'appelle « KMS Tube » (avant « KMS »). L'identifiant
  `com.mediashield.tube`, la signature et le nom du fichier `KMS.apk` ne changent pas : la mise à jour s'installe par-dessus et les
  anciens liens marchent. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-22-avant-kms-tube`.
- **Infos dans « À propos »** (22/12/2026, demande d'Ahmed) : Ahmed El Farissi, www.kmsgen.com, contact@kmsgen.com (`shared/.../Constants.kt`, `AboutPage.kt`),
  nom et logo KMS Tube en haut ; les liens et la licence NewPipe restent. Sauvegarde : `sauvegarde-mobile-2026-12-22-avant-infos`.
- **Lecture en HLS** (23/12/2026) : YouTube coupe les fichiers classiques (403) après 1 Mo sur une partie des appareils, donc
  les vidéos s'arrêtaient au bout de quelques secondes. `player/resolver/KmsHls.java` lit la version HLS (qualité choisie dans
  le lecteur respectée) et revient au fichier classique si elle échoue (`Player.onPlayerError`). Les téléchargements
  utilisent toujours les fichiers classiques. Extracteur 0.27.2.
- **Reels, gestes** (23/12/2026, demande d'Ahmed) : lecture/pause seulement sur le bouton ou juste autour (24 dp), ailleurs un
  toucher affiche/cache les commandes (remplace le choix du 14/12) ; glisser haut/bas = Reel suivant/précédent ; un Reel démarre
  toujours seul (aussi en 4G), depuis le début, et aussi quand on le rouvre (`kmsJustOpened`). `MainPlayerGestureListener.kt`,
  `KmsReels.kt`. Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-23-avant-hls`.
- **Accueil sans directs** (23/12/2026, demande d'Ahmed) : « Tous » montre les Reels, puis les vidéos des abonnements avec une vidéo
  similaire toutes les 3 vidéos (30 au maximum) ; les directs et les vidéos annoncées n'y sont plus (les directs restent dans
  « En direct »), et « Non regardées » cache aussi les directs. `FeedFragment.kmsFilter`, `KmsSuggestions.mix`.
  Sauvegarde d'avant : branche `sauvegarde-mobile-2026-12-23-avant-accueil-sans-direct`.
- **Essais** : branche `essai-kms`, avec un faux serveur vidéo (`essai/serveur.py`) car YouTube bloque les téléphones virtuels.
- **Petite fenêtre flottante** (24/12/2026, demande d'Ahmed, comme YouTube Premium) : une vidéo réduite continue dans une petite
  fenêtre. Dans l'appli : `fragments/detail/KmsFloatingVideo.kt` rétrécit la page entière et la découpe autour de l'image
  (l'image n'est jamais déplacée dans une autre vue, sinon écran noir) ; boutons et gestes dans `views/KmsFloatPanel.kt`
  (déplacer, deux doigts pour agrandir, toucher pour rouvrir, croix, ou la pousser dehors par le bord où elle est rangée). Une vidéo
  choisie dans une liste pendant ce temps repart d'un historique vide (`kmsForgetPreviousVideos`) : « retour » la réduit à son
  tour. Hors de l'appli : « picture-in-picture » d'Android, sans
  autorisation (`player/helper/KmsPip.kt`, `MainActivity.onUserLeaveHint`), donc `configChanges` dans le manifeste et
  `MainActivity.onConfigurationChanged` qui reconstruit l'écran quand le téléphone tourne. Réglages : Personnaliser → Lecteur
  vidéo. Sans lecteur vidéo (audio en arrière-plan), l'ancienne barre du bas reste. Sauvegarde d'avant : branche
  `sauvegarde-mobile-2026-12-24-avant-fenetre-flottante`. Essais : branche `essai-flottant`
  (Android 11, 14, 15 tablette et 16 ; fausses vidéos d'essai, à ne jamais fusionner).
  Pièges réglés, à ne pas casser : `PlayerService.onTaskRemoved` ignore la page `RouterActivity` (sinon toucher un lien YouTube
  dans une autre appli pendant la petite fenêtre fermait KMS Tube) ; `MainActivity` attend la fin des tailles intermédiaires
  d'Android et vérifie elle-même le retour en grand (`kmsCheckBackFromPip`) ; mode clair ou sombre choisi dans `App.onCreate`
  (sinon icônes noires sur bleu nuit sous la vidéo, Android 15 et 16).
- **Barre du haut sous l'heure, et « Coller »** (25/12/2026, signalé par Ahmed avec une capture) : après un Reel réduit en tirant son
  titre puis fermé dans la petite fenêtre, l'écran restait en « plein écran » alors que la page vidéo était fermée : la barre de
  recherche passait sous l'heure et les appuis allaient au téléphone, donc pas de menu « Coller ». `showSystemUIPartially` ne le
  fait plus que si la page vidéo est ouverte (`kmsIsPageOpen`), et `VideoDetailFragment.kmsRestoreSystemUi` remet l'écran normal à la
  fermeture. En plus : bouton « Coller » dans la recherche vide (`fragments/list/search/KmsPaste.kt`) ; un lien collé s'ouvre tout de suite.
- **Chaîne et titre pendant un Reel** (25/12/2026, demande d'Ahmed) : en bas à gauche (`kmsReelInfo` dans `player.xml`,
  `MainPlayerUi.kmsShowReelInfo`). Toucher la chaîne l'ouvre (le Reel continue en petit) ; toucher le titre le déplie.
- **Menus à ranger avec le doigt** (25/12/2026, demande d'Ahmed) : appui long sur un bouton, puis on le glisse ; relâché sur place, il
  propose de le renommer, l'enlever, en ajouter un. Menu de l'accueil (`local/feed/KmsMenuEditor.kt`), catégories des téléchargements
  (`download/KmsDownloadsActivity.kt`) et onglets du bas (`MainFragment.kmsSetupTabDrag`), avec le même code (`views/KmsDragSort.kt`).
  Piège réglé : `kmsSaveTabs` refait les onglets APRÈS l'enregistrement, pas pendant, sinon une page remplacée est encore prévenue du
  changement et l'appli s'arrête.
- **Catégorie choisie au téléchargement** (25/12/2026, demande d'Ahmed) : rangée « Catégorie » de la fenêtre de téléchargement
  (`download/KmsCategoryPicker.kt`), la catégorie qui correspond au sujet donné par YouTube est déjà choisie, « + Nouvelle catégorie » au bout.
- **Suggestions et Reels selon ce qui est regardé** (25/12/2026, signalé par Ahmed : rien à voir avec ce qu'il regarde) : sans compte,
  YouTube complète les « vidéos similaires » avec des vidéos à la mode sans rapport. Elles ne servent plus. `local/feed/KmsInterests.kt`
  tire des sujets des titres de l'historique (qui reste sur le téléphone), `KmsSuggestions.kt` les cherche et vérifie chaque titre,
  `KmsReelSearch.kt` cherche des Shorts sur les mêmes sujets (l'extracteur les ignore), `KmsReels.kt` en met deux pour un Reel d'une
  chaîne suivie. Dans « Tous », les abonnements vraiment regardés passent devant, avec une suggestion après chaque vidéo. Dernière
  liste gardée sur le téléphone (`KmsListCache.kt`) pour un accueil immédiat. Essais : `app/src/test/.../KmsInterestsTest.kt`, `KmsMenuTest.kt`.
  Sauvegarde d'avant ces cinq points : branche `sauvegarde-mobile-2026-12-25-avant-suggestions-et-menus`.
- **Langues proposées** (25/12/2026, demande d'Ahmed) : arabe et français d'abord, puis anglais et espagnol ; les autres langues ne sont
  plus proposées (les abonnements restent tous là). `local/feed/KmsLanguages.kt` reconnaît la langue d'un titre (alphabet, puis
  `res/raw/kms_words.txt`, tirée de wordfreq, données CC BY-SA 4.0, citée dans « À propos » → licences) ; suggestions, Reels et vidéos similaires sont
  rangés avec. Réglages : Personnaliser → Accueil, « Langues proposées d'abord » et « Langues proposées ensuite ». Première installation :
  la langue du téléphone et celles déjà regardées ; après une mise à jour d'un téléphone en français, arabe, anglais ou espagnol : le choix d'Ahmed.
- **Vrais titres** (25/12/2026) : sans compte, YouTube traduit une partie des titres en anglais (71 % de titres d'origine), donc une vidéo arabe passait
  pour anglaise. `util/KmsOriginalTitles.kt` demande la recherche, les chaînes et les pages vidéo en zoulou, langue vers laquelle YouTube ne
  traduit rien (98 %), et remet en anglais les dates et mentions que l'extracteur lit. Un panneau d'aide (numéros d'urgence), une
  erreur ou une limite d'âge inconnue est redemandé en anglais. Perdu : la mention « chaîne du service public » sous une vidéo (RFI, PBS).
- **Accueil sans écran de chargement** (25/12/2026, signalé par Ahmed avec une capture « 23/27 ») : la liste reste affichée et utilisable
  pendant la recherche des nouveautés, avec seulement un trait fin sous les menus. Si on a déjà fait défiler, la nouvelle liste attend la
  pastille « ↑ Nouvelles vidéos » en haut (elle reste jusqu'à ce qu'on la touche ou qu'on remonte). Formes grises seulement au tout premier démarrage. `FeedFragment.kt`, `FeedViewModel.loaded`.
- **Messages au nom de KMS Tube** (25/12/2026) : notifications, mises à jour et erreurs disaient encore « NewPipe » (fr, ar, nl, es, en). La
  licence, les liens et les remerciements NewPipe restent.
- **Écran d'ouverture bleu nuit** (25/12/2026) : sur un téléphone en mode clair, l'appli s'ouvrait encore sur le rouge de NewPipe
  (`drawable-v23/splash_background.xml`, `Base.OpeningTheme`).
  Sauvegarde d'avant ces cinq points : branche `sauvegarde-mobile-2026-12-25-avant-langues`.
