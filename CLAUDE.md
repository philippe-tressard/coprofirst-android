<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# CLAUDE.md — CoproFirst-Android

## ⚠️ Socle commun d'abord

Bonnes pratiques valables pour tous les projets : `~/.claude/standards/`
(routage : `~/.claude/CLAUDE.md` §1). Ce fichier ne contient que l'instanciation
CoproFirst-Android ; les garde-fous non négociables sont dans `~/.claude/projets.json`,
affichés à chaque session. Déclencheurs du projet : `.claude/coprofirst-android-preflight.md`.

## Stack et état

- **Application Android native en Kotlin et Jetpack Compose**, en français et en anglais (#470,
  chantier bilingue coprofirst#3291, `standards/11` §8) : le français est la langue source et
  par défaut (`values/`, clés en français), l'anglais est `values-en/`, tenu complet et fidèle au
  glossaire du serveur (`contrat/glossaire.json` : terme, forme courte admise, traductions retirées
  refusées partout ; les notions tranchées par le serveur y sont depuis 1.2.0, un autre emploi du mot se
  déclare dans `HORS_GLOSSAIRE`, #497) et sans
  homonyme — un anglais par notion, comme `lint:catalogue` (`HOMONYMES_ADMIS`, #491) ; un nombre suivi d'un nom
  invariable (mois, avis) en `<plurals>`, l'anglais s'accordant à 1 comme la forme `|singulier` du site (#524) — par
  `scripts/test_traductions.py` — et, pour la même source française, dit ce que dit le site
  (`catalogueAnglais` des tables, sauf `DIVERGENCES` déclarées ; la notion minoritaire d'un mot, à sa clé à
  contexte — `Titre|rubrique`, déclarée dans `CONTEXTES`, jamais affichée, #508 : `scripts/test_traductions_site.py`,
  #489) ; aucun texte
  affiché n'est écrit dans le Kotlin (`scripts/test_litteraux.py`), et une phrase ne se recolle pas de deux ressources
  (`scripts/test_phrases_entieres.py`, #565, comme le site) ; un libellé GÉNÉRÉ d'une table se lit
  dans la langue de l'interface, `selon(fr, en)` d'une table calculée à la lecture, l'anglais lu au
  `catalogueAnglais` du site au build — une clé absente l'arrête (`libelles` de `scripts/generer_tables.py`, #474). La langue appliquée est le
  choix du compte (Profil › Langue), sinon celle de l'appareil (`LangueAppliquee`, comme l'iOS) ;
  les tests d'interface tournent en français (`ExecuteurEnFrancais`).
  Décision du 15/11/2026 (Philippe) : l'app Android rejoint l'iOS, qui restait
  « iOS seul » au 01/11 (coprofirst#2460) — native, pas une WebView, comme l'iOS.
- **Gradle** (wrapper épinglé, empreinte de la distribution vérifiée) ; versions dans
  `gradle/libs.versions.toml`, la seule liste ; l'empreinte de chaque artefact téléchargé est vérifiée
  (`gradle/verification-metadata.xml`, #369) : une dépendance qui change, PR Dependabot comprise, se régénère au poste
  par `python3 scripts/regenerer_empreintes.py`, commitée sur sa branche (`scripts/test_empreintes_gradle.py`). JDK 21. `compileSdk` 37.2,
  `targetSdk` 37, `minSdk` 26.
- **Client d'API** : module `client-api`, généré à chaque build par
  openapi-generator (Kotlin, kotlinx.serialization) depuis `contrat/openapi.json`,
  la pièce jointe de la release de coprofirst au **plancher** (`contrat/plancher.env`),
  recopiée à l'octet par `bash scripts/importer-contrat.sh` ; la CI rejoue
  `--verifier`. Rien de généré n'est versionné. Les chemins s'entendent sous `/api`. Une valeur
  d'énumération qu'une installation plus récente ajoute se lit `UNKNOWN_DEFAULT_OPEN_API`, jamais une
  réponse qui tombe (#424, `EnumerationsInconnuesTest`) : un `when` sur une énumération générée la traite, et une valeur inconnue se dit par `ReplisServis`, jamais par son code (#430, `scripts/test_replis_servis.py`) ; un texte servi — libellé, référentiel, badge du fil, phrase d'un refus, type et étage d'un lot, bâtiment et logement d'un compte, titre, détail et étiquettes d'une carte du fil, rôle et nom d'un auteur, motif d'un refus de la Communauté, période du reporting — (dans la langue de la requête : `Accept-Language` de `ClientHttp`) s'affiche tel quel et ne se compare à aucun texte — une décision se prend sur le code servi (#500, #512, #517, #526, #528, #543, #545, #547, `scripts/test_libelles_servis.py`).
  **Au-dessus du plancher** (#282, comme l'iOS) : `AU_DESSUS`, `GREFFES`, `CHAMPS`, `PARAMETRES` et `VALEURS` de
  `contrat/plancher.env` greffent au client des chemins nommés et des champs (#412), paramètres de requête (#772) facultatifs et valeurs d'énumération (#779), seules, dans un champ (`Schéma.champ.valeur`) ou dans un paramètre (`/route?parametre.valeur`, #803), d'une release plus récente — un champ REQUIS né après la porte de sa route, ou greffé à un schéma du plancher (#664), se déclare dans `FACULTATIFS`, sinon une installation plus ancienne ne se lit plus (#661) ; `ECARTEES` nomme les routes dépréciées du plancher que le client ne compile pas (#747, coprofirst#3271) ; une route du plancher dont le corps ne gagne que des champs facultatifs, dans `CORPS` (#758) ; une méthode qu'une route du plancher gagne, dans `METHODES` (#798) ; une réponse du plancher servie enrichie, dans `REPONSES` (#812)
  (recopiée dans contrat/au-dessus/, qui n'existe que tant que `AU_DESSUS` est posé), appelés derrière une porte (`VersionContrat`, `Installation.sert`) — une nouveauté que le contrat ne date pas (un fichier du site,
  le manuel anglais #485 l'a eue jusqu'au plancher v3.149.3, #471), derrière la version logicielle servie (`Installation.sertLeLogiciel`), morte quand le logiciel servi le plus ancien l'atteint, jamais quand `PLANCHER` l'atteint (le plancher se mesure sur le contrat : `--plancher` refuse une porte logicielle tant qu'une installation sert un logiciel sous lui, #631) ;
  une greffe ou une porte que le plancher atteint est refusée (build, `InstallationTest`).
- **État** : il se lit dans `README.md` (« Ce que fait l'app ») et les issues
  ouvertes.
- **L'app iOS est la référence fonctionnelle** (consigne de Philippe, 15/11/2026) :
  l'Android tend vers elle — mêmes écrans, mêmes parcours, mêmes libellés, mêmes choix
  (`philippe-tressard/coprofirst-ios`, `Parite/PARITE.md`). Une question technique se
  tranche par le choix que l'iOS a fait ; on en reprend le comportement, jamais le code.
  Une règle d'outillage écrite des deux côtés (jumeau) se déclare dans `scripts/jumeaux_ios.py`, la seule
  liste, que la concordance quotidienne compare à l'iOS (`--jumeaux`, #534).
  Une divergence se **déclare** (« Divergence déclarée ») dans le commentaire du code et dans
  la PR : **définitive** (une contrainte d'Android), avec sa raison et sans ticket ; **d'étape**
  (« pas encore », « d'ici là »…), avec le ticket OUVERT qui la résorbe — `scripts/test_divergences.py`
  refuse une étape sans `#N`, et la concordance quotidienne un ticket clos encore attendu (#336,
  #338). La liste : `git grep -n -i "divergence déclarée"`.
- **Version** : elle se DÉDUIT au build racine (`build.gradle.kts`, `versionDeGit`, commune au
  téléphone et à la montre) — code = nombre de
  commits, nom = `coprofirst.version.base` (gradle.properties) + `.` + code. **Aucune PR
  ne la touche** (pas de commit « Version x.y.z ») : plusieurs sessions en parallèle se
  la disputaient. La base ne change que sur une décision de sortie ; `verifier-depot.sh`
  refuse une version écrite à la main.
- **Identifiant** `fr.coprofirst.app`, aligné sur l'iOS ; il se fige à la première
  publication. Signature **au poste** seulement, jamais en CI. Aucune publication
  (Play Console, piste de test ouverte) sans demande explicite de Philippe.
- **Dépôt** : `philippe-tressard/coprofirst-android`, public, branche `main`. Je
  fusionne mes PR moi-même (champ `fusion` du registre), CI verte, puis compte rendu.
  Protection de `main` (elle se lit par `gh api repos/philippe-tressard/coprofirst-android/branches/main/protection`) :
  les checks requis, sans exiger d'être à jour ; aucune file de fusion — le filet est la CI de
  chaque commit de `main`, et de chaque nuit (`standards/09` §8 bis, `scripts/verifier_ci.py`). Les administrateurs
  soumis aux checks comme les autres dépôts du projet : geste de Philippe, #328.
  Les commits portent l'adresse *noreply* de GitHub, réglée dans la configuration
  **locale** du clone.

## Ce qui est propre à ce projet

- **Licence** : AGPL-3.0-or-later **avec des permissions additionnelles** (GPL §7) —
  les magasins Android, et la liaison avec Firebase Messaging et Wearable seulement (point 4,
  16/11/2026, restreint le 17/11/2026, rouvert à Firebase Messaging le 18/11/2026, voie A, #280 ;
  `scripts/verifier_dependances_google.py` refuse toute autre bibliothèque `com.google.android.gms`/`com.google.firebase`
  déclarée, et le build des deux apps toute bibliothèque embarquée que ces deux-là ne requièrent pas,
  `scripts/generer_composants_tiers.py`) — `LICENSES/LicenseRef-CoproFirst-Magasins.txt`. Chaque
  fichier se déclare `AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins`.
  `LICENSE` se réassemble par `bash scripts/verifier-depot.sh --ecrire-licence`.
- **Le logo** de CoproFirst est intégré (icône adaptative, médaillon de l'accueil)
  sous sa licence propre `LicenseRef-CoproFirst-Logo`, élargie à l'app Android
  (usage 5, coprofirst#2743, à partir de `LOGO` de `contrat/plancher.env`). Le dessin
  et la licence sont recopiés à l'identique (`scripts/importer-logo.sh`, vérifié en
  CI) ; le format d'Android en est généré au build (`scripts/generer_logo.py`, qui
  refuse tout élément qu'il ne sait pas rendre) — jamais redessiné ni recoloré.
- **Ce dépôt ne recopie de coprofirst que des pièces publiées, à l'octet, vérifiées en CI** —
  jamais son code : les pièces jointes à la release du plancher et leurs textes de licence
  (la liste : `PIECES` et `LICENCES` de `scripts/importer-contrat.sh`, dans `contrat/` et
  `LICENSES/`) — le glossaire, les tables du site et les constantes, chacun de son étiquette (`GLOSSAIRE`,
  `TABLES`, `CONSTANTES` — des constantes qui n'AJOUTENT rien qu'au plancher ; `ETIQUETTES` de l'importeur)
  quand une release plus récente les change sans toucher l'API et sans que le plancher la suive
  (#481, #483, #497 ; refusée, donc vidée, à la montée) —, le logo et sa licence lus à l'étiquette `LOGO` (`COPIES` de
  `scripts/importer-logo.sh`, ci-dessous) ; et de coprofirst-site, le contenu de la vitrine
  à un commit nommé, sans le lien de version du pied, comme l'iOS (`scripts/importer-vitrine.sh`, #622). Les **palettes** se
  génèrent au build (`scripts/generer_charte.py`, testé par `verifier-depot.sh`) : la
  charte `seine`, celle de la résidence dès qu'elle est reconnue (`site_palette`), clair
  et sombre — `ThemeCoproFirst` les donne à Material, `LocalCouleurs` pour le reste.
  Le bouton plein s'écrit une fois, `commun/Boutons.kt` (`BoutonPlein`, `BoutonPleinDestructif` ; `verifier-depot.sh` le tient). Un besoin côté serveur devient un ticket dans
  coprofirst, jamais une modification de `/Volumes/Data/Dev/5hostachy` d'ici.
- **Installation** : aucun annuaire — démo, adresse saisie, QR, lien d'application ;
  l'énumération des installations est interdite (spec `multi-coproprietes.md`
  §4.1 bis de coprofirst).
- **Téléphone et montre partagent**, sans recopie (#206) : `:partage` (Kotlin pur : client
  HTTP, formats, alerte reçue, lecture du HTML) et `:partage-android` (ce qui demande
  Android : chiffrement au Keystore, rendu du texte riche `TexteDuSite`, palettes, logo,
  tracés des icônes, types d'alerte, lectures gardées hors ligne et leurs libellés,
  constantes du serveur générées, le lot de la mesure d'audience et la classe de l'appareil, #434 ; son `R` : `fr.coprofirst.app.partage.R`). SDK, Java et lint de tout module
  Android : `reglagesCommuns` du build racine ; le périmètre de `verifier-depot.sh` se lit
  dans `settings.gradle.kts`.
- **Composants communs** : leur API est `docs/COMPOSANTS.md` — le contrat des écrans, confronté au code par
  `scripts/test_composants.py` (#321 : identifiants cités, partagés nommés, aucun « à venir ») ;
  un écran la consomme sans la modifier, un besoin devient un ticket. Un écran = un
  paquet `fonctions/<menu>` qui s'inscrit lui-même (`Inscription.kt`, ses tables par
  `scripts/generer_tables_<menu>.py`) : il ne touche ni la navigation ni le build (#109).
- **Réseau** : un seul client HTTP, `ClientHttp.partage` (module `:partage`, que la montre
  partage aussi, #206 ; `verifier-depot.sh` refuse tout autre client) (aucune redirection
  suivie, clair refusé par le manifeste), décliné par hôte avec ses cookies en mémoire
  (`SessionsParHote`) ; aucune requête ni route écrite à la main — `verifier-depot.sh`
  le refuse, sauf dans les dispenses nommées de `DISPENSES_REQUETE` : `PreuveHote.kt` (le
  fichier d'association n'est pas une route de l'API), `commun/pieces/FichierProtege.kt`
  (les fichiers de `/uploads/`, servis derrière la session hors du contrat ; l'hôte de la
  session seul), `entree/vitrine/VitrineDuSite.kt` (le contenu public de la vitrine,
  relu à chaque lancement, sans cookie, à une adresse constante par langue, #475), `NulsExplicites.kt` (le
  décorateur du client généré qui envoie un champ à `null`, #209) et `AppelsACouper.kt` (celui qui coupe un envoi arrêté, #798) — `scripts/test_claude_md.py`
  tient cette liste égale à celle du script. Ces règles lisent `src/main` et `src/debug` de
  chaque module, `:client-api` compris (#319).
- **Mot de passe** : un seul chemin, la garde de l'hôte (`GardeHote`, comme l'iOS) —
  un hôte jamais vu se confirme avant tout envoi. Le plancher du contrat (`VERSION_CONTRAT_PLANCHER`)
  est généré depuis `contrat/openapi.json` ; une installation qui sert un contrat plus
  ancien ne s'ouvre pas.
- **Sauvegarde** : rien ne quitte l'appareil (`ressources-communes/xml/regles_extraction.xml`,
  `regles_sauvegarde.xml`, communes au téléphone et à la montre) — la session se relit par l'API.
- **Contrôles** : `bash scripts/verifier-depot.sh` (500 lignes, signalées dès 470, et aucune ligne de script de plus de 200 caractères —
  `scripts/test_lignes_scripts.py`, #535 ; ses motifs par famille dans `scripts/motifs-*.sh`, qu'il lit seul ; encodage, modes,
  syntaxe, LICENSE, couleurs et requêtes écrites à la main, règles servies recopiées — `scripts/test_regles_servies.py`, #334,
  pendant de celui de l'iOS ; code mort — une déclaration livrée que rien de livré ne nomme, une doublure de test vivant
  dans `app/src/debug`, que les tests JVM et d'interface lisent tous deux : `scripts/test_code_mort.py`, #540 ; une fonction des scripts écrite deux
  fois — sa conduite commune dans un voisin, `tables_communes.lancer` des générateurs, `juges_communs` des juges : `scripts/test_clones_scripts.py`, #533 ;
  clones — les blocs recopiés du Kotlin livré, même renommés, sous un plafond qui ne fait que descendre : `scripts/test_clones_kotlin.py`, #541) et `reuse lint`, rejoués par le hook
  pre-commit (armé par `git config core.hooksPath .githooks`) et par la CI ;
  `bash scripts/pipeline.sh` (la CI hors émulateur : le job « Dépôt », puis les tâches du job « Build » et la compilation
  des tests d'interface des deux apps, lint en erreurs — `scripts/verifier_ci.py` le tient égal à `ci.yml` ; `pipeline.sh <tâches>` pour une partie) —
  **au poste, aucun `./gradlew` lourd en direct** : il passe par `pipeline.sh`, sous le verrou commun ; tests d'interface (`app/src/androidTest`, serveur local en HTTPS,
  repères = identifiants d'accessibilité de l'iOS, déclarés une fois dans l'objet du menu et cités par le code et les tests — `scripts/test_reperes.py`, #536 ; tout toucher passe par `toucher`,
  `tests-interface-communs/…/commun/Gestes.kt`, commun au téléphone et à la montre (#216), qui amène l'élément à l'écran avant de toucher — un
  `performClick` direct se perd hors de l'écran, `verifier-depot.sh` le refuse, comme le retour par Espresso — `retourDuSysteme`, #364 ; règle
  `junit4.v2.createComposeRule`, effets au fil principal — la v1 est refusée) ; une réponse du serveur simulé s'écrit une fois, `tests-reseau-communs` (`reponseJson`, `repondre`, `repartiteur`, #532) en CI, job « Interface », et au poste
  par `bash scripts/tests-interface.sh` — une seule tâche lourde au poste à la fois
  (pas d'émulateur pendant une suite xcodebuild ou un autre émulateur), émulateur
  arrêté à la fin. Le poste est partagé : Gradle y tourne à deux workers et sur un
  démon commun aux worktrees (`gradle.properties`) — jamais `--no-daemon` au poste ;
  la CI relève la borne (`--max-workers=4`). Chaque job Gradle de la CI se prépare par
  `.github/actions/preparer-android` (image d'émulateur en cache, téléchargements réessayés,
  #232, ceux de Gradle une minute : `scripts/test_reessais_gradle.py`, #708, et les descriptions des dépendances dans leur propre cache : `scripts/test_cache_descriptions.py`, #751 ; `scripts/verifier_ci.py` le tient). Chaque job de chaque workflow finit par l'alerte
  (`scripts/signaler_ci.py --signaler` : un rouge de `main` ou d'un passage planifié ouvre ou complète
  un ticket, une PR jamais, #345) et chaque émulateur s'arrête en temps borné
  (`scripts/arreter_emulateur.py`, #315), après le juge des rapports de ses tests : aucun test joué
  ou une instrumentation tombée rend rouge, aucun rapport rend INCONNU — le code de Gradle ne fait
  pas foi (#477) ; une suite se coupe à sa propre borne, sous la limite du job, et rend INCONNU en le disant (`scripts/borne_ci.py`,
  #844) — `scripts/verifier_ci.py` refuse un job sans l'un ou l'autre, et un cache de build ouvert : fermé
  sur la mesure de #537 (`CACHE_FERME`). Ce que « Build » joue est une décision mesurée, `scripts/build_ci.py` (#562) :
  R8 à chaque PR, le lint vital à chaque push sur main (hors PR), le lint des sources de test coupé.
- **Ni rejeu inutile, ni attente d'une faute déjà visible au poste** (#755, décision de Philippe du 27/12/2026) :
  une fusion ne rejoue pas les tests d'émulateur que sa PR a jugés verts sur le même arbre, et la nuit joue tout
  (`scripts/deja_juge.py`) ; avant de soumettre, `gh run rerun <passage de main>` rejoue tout sur le commit exact. Un ou
  deux tests d'interface tombés se rejouent seuls, une fois, toujours consignés (artefact `instable-<test>`), et bloquent
  à leur troisième chute en 14 jours (`scripts/rejeu_instable.py`) : ils se réparent, ils ne se relancent pas. Aucune
  branche ne part sans que toutes ses cibles compilent, tests compris (pre-push, `scripts/compiler-avant-envoi.sh`).
