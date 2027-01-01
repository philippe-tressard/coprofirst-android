<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Les composants communs — l'API des écrans

Ce document est le **contrat** entre la couche commune (charte, navigation, `commun/`,
`session/`) et les écrans des menus. Un écran **consomme** cette API ; il ne la modifie
pas. Un besoin qu'elle ne couvre pas devient un **ticket** (étiquette `commun`), traité
par la session qui tient la couche commune — jamais un contournement local.

Chaque composant reprend le comportement de son pendant iOS (nommé entre parenthèses) :
l'app iOS est la référence fonctionnelle (`CLAUDE.md`).

## Sommaire

Ce document porte les règles et le socle (navigation, session, écran, charte). La suite :

- [`composants/presentation.md`](composants/presentation.md) — avis éphémère, pages à
  onglets, cloche, formats, texte du site, pièces jointes, feuille pleine ;
- [`composants/contenus.md`](composants/contenus.md) — qui la lit et où, périmètres, aperçu
  servi, personnes de l'annuaire, fil des réponses, signalement, masquage d'un auteur, fiche
  d'un sondage, accès, file des validations.

Un chapitre neuf va dans le fichier de son thème ; aucun ne dépasse 500 lignes
(`verifier-depot.sh`).

## Règles

1. **Un écran = un paquet, qui s'inscrit lui-même (#109).** Le paquet
   `fr.coprofirst.app.fonctions.<menu>` (et ses tests sous le même paquet) porte son
   `Inscription.kt` : un `object Inscription<Menu> : InscriptionDeMenu` qui déclare ses
   pages (`ecrans`) et ses fiches (`fiches`). `scripts/generer_registre.py` les collecte au
   build ; ses tables, s'il en a, viennent de `scripts/generer_tables_<menu>.py`, découvert
   par convention. Un écran ne touche ni `charte/`, ni `commun/`, ni `session/`, ni
   `entree/`, ni `navigation/`, ni `app/build.gradle.kts` — `verifier-depot.sh` refuse que
   la navigation ou le build nomment un menu : deux sessions parallèles ne se rencontrent
   plus sur aucun fichier commun.
2. **Un service par menu** : une `interface Service<Menu>` (ce dont l'écran a besoin),
   sa réalisation `Service<Menu>Api` par le client généré, à travers
   `SessionOuverte.appeler` — et, pour les tests et les aperçus, une réalisation simulée.
3. **Aucune requête ni route à la main**, **aucune couleur à la main**, **aucun format de
   date ou de nombre à la main**, **aucun `Button` de Material** : `verifier-depot.sh`
   les refuse.
4. **Ce que l'iOS laisse au site reste au site**, et l'écran le dit.
5. **Pas de version dans une PR** : elle se déduit au build (`CLAUDE.md`, « Version »).
6. **Fusion** : la PR s'arme en fusion automatique dès qu'elle est ouverte —
   `gh pr merge <n> --auto --squash` ; elle fusionne seule quand les checks requis de
   `main` sont verts (leur liste se lit dans la protection de `main`, `CLAUDE.md`), et sa
   branche se supprime. Une CI rouge se corrige
   dans la PR ; on ne désarme pas pour fusionner autrement.

## Un écran de menu, de bout en bout

```kotlin
// app/src/main/java/fr/coprofirst/app/fonctions/profil/EcranProfil.kt
package fr.coprofirst.app.fonctions.profil

@Composable
fun EcranProfil(contexte: ContexteDeMenu) {
    val service = remember(contexte.session) { ServiceProfilApi(contexte.session) }
    Chargement(charger = { service.moi() }, squelette = { Carte { Text("Prénom Nom") } }) { moi, _ ->
        Carte { Text(FormatsDuSite.nomServi(moi.nomAffiche)) }
    }
}
```

et son inscription, `fonctions/profil/Inscription.kt` :

```kotlin
object InscriptionProfil : InscriptionDeMenu {
    override val ecrans: Map<String, EcranDeMenu> = mapOf(
        "profil" to { contexte -> EcranProfil(contexte) },
    )
}
```

`ContexteDeMenu` donne à l'écran : `page` (sa page : `titre`, `route`…), `session`
(`SessionOuverte`, pour ses services), `droits` (`DroitsOnglet` du compte : `cs`,
`administrateur`, `locataire`… — un geste fin se juge sur le `peut_*` servi avec l'objet,
jamais sur ces droits seuls), `sortie` (`GestesDeSortie` : `deconnecter()`,
`oublierTout()` — toujours confirmés par `ConfirmationDeSortie` ; `changerDeResidence(installation?)`, `residencesConnues()` pour la feuille « Résidences », #180), `apparence`
(`Apparence` : le thème de l'appareil, `choix`, `options`, `choisir(valeur)`) et `barre`
(la barre du haut : `ActionsDeBarre(contexte) { IconButton(…) }` y pose les actions de
l'écran — le `toolbar` de l'iOS ; elles se retirent quand l'écran se quitte). `relireDroits()` relit les droits du compte (GET /auth/me) après un geste qui les change — un rôle qu'on se retire : la barre et les onglets suivent aussitôt (`rafraichirProfil` de l'iOS, #87). Il rend le compte relu (`null` : illisible, les droits d'avant restent) : un écran qui relit à son ouverture — Mes lots, comme `AccesView` de l'iOS — lit celui-là, son `contexte` étant d'avant la relecture. `questionMesure` porte la question de la mesure d'audience (#757) pour le Profil ; `null` là où l'installation ne la pose pas. `idDuCompte` est l'identifiant du compte qui lit (« votre compte » d'une fiche d'utilisateur) ; `null` tant que la résidence ne l'a pas lu. Un menu ne relit pas GET /auth/me lui-même : la résidence et le Profil seuls, hors dispenses nommées (`scripts/test_lecture_compte.py`, #538). Le titre de la page est posé par la barre : l'écran n'en
pose pas. Une page sans ligne au registre affiche « Bientôt ».

**La porte** (#85) — `contexte.ouvrir(destination)` mène d'un écran ailleurs, sans toucher à
la barre ni dépendre du code d'un autre menu : `Destination.Page(id, onglet?, sous?)` (une page de la barre
ou de « Plus », ouverte sur l'onglet visé d'une page à onglets, #657, et sur son sous-onglet, #770 : l'écran lit `contexte.ongletVise`, un `OngletVise`, comme clé de l'onglet qu'il tient), `Destination.Element(nature, id)` (la fiche d'un élément, poussée par-dessus
la page ouverte, avec retour), `Destination.Notifications` (la cloche). Elle rend `false`
quand rien ne la porte dans l'app (page que le compte ne voit pas, fiche non déclarée) :
l'écran garde son repli, « Voir sur le site » par exemple. Un menu **déclare** les éléments
qu'il sait ouvrir, par nature (celles du fil : `affaire`, `sondage`), dans SON
inscription :

```kotlin
    override val fiches: Map<String, FicheDeMenu> = mapOf(
        "affaire" to FicheDeMenu(R.string.affaire_titre) { contexte, id -> DetailAffaire(contexte, id) },
    )
```

## Navigation — `fr.coprofirst.app.navigation` (à la couche commune)

| API | Pendant iOS | Rôle |
|---|---|---|
| `RegistreDesMenus` | `RegistreDesMenus` | id de page → écran ; « Bientôt » sinon. COMPOSÉ des inscriptions (`RegistreGenere`, généré) : une page ou une fiche inscrite deux fois arrête l'app — et `RegistreTest` avant elle. |
| `InscriptionDeMenu`, `EcranDeMenu` | — | Ce qu'un menu inscrit depuis son paquet (`fonctions/<menu>/Inscription.kt`) : `ecrans`, `fiches`. |
| `ContexteDeMenu` | `ContexteDeMenu` | Ce qu'un écran reçoit. |
| `DroitsOnglet`, `PagesOuvertes`, `OngletsDuSite.ouverts(page, droits)`, `OngletDuSite` | idem | Qui voit quelle page : son public (`PageDeNavigation.acces`, généré) dans `acces_menu` servi (`DroitsOnglet.accesMenu`, #333) ; quel onglet : les tables générées. `OngletDuSite` : un onglet ouvert (`id`, `libelle`, sa réserve). L'accueil de la barre : `OrdrePages.accueil`. |
| `PagesParDefaut`, `OrdrePages`, `Installation.pages` | idem | La barre : ordre servi (`pages_order`), libellés (`page_config_*`). `PagesParDefaut.horsMenu` : les pages sans entrée de menu (profil, notifications). |
| `OngletsDuSite.descriptifs[page]`, `OngletsDuSite.routes[page]` | `Tables<Menu>.descriptifs`, `.routes` | Le descriptif et l'adresse sur le site de chaque onglet (générés). Un écran n'affiche pas la table brute : il passe par `DescriptifsRelus`. |
| `DescriptifsRelus.affiche(page, onglet)`, `.tus`, `.gardes` | `DescriptifsRelus.affiches(_:page:)` | Le descriptif qu'un onglet porté affiche, relu (#418) : tu (sa raison) quand il promet un geste resté au site, gardé sur l'empreinte du texte relu. `scripts/test_descriptifs.py` refuse un onglet porté non classé, un texte gardé changé, une ligne qui ne sert plus, une lecture brute hors de `DescriptifsRelus`, `PageAOnglets` et `OngletSurLeSite`. |
| `EcranResidence` | `OngletsView` | La barre (4 pages + « Plus ») ; en haut, la cloche. En fenêtre large (≥ 600 dp, `PresentationNavigation.pour(largeur)`, jamais l'appareil), la barre latérale (`BarreLaterale`, repères `barre.<id>`) : toutes les pages, puis Profil et À propos (#69). Un pliable déplié EN LIVRE (`LocalPosture`, pli vertical) : le carnet — les intercalaires sur la tranche (`Intercalaires`, repères `carnet.<id>`, ceux de l'iOS), et le marque-page (`LocalMarquesPages`, pliable seul) qui rouvre la résidence où on l'avait refermée (#242). Chaque ouverture (`ouverture`, `OuvertureResidence`, posée par `EtatEntree.ouvrir`) est une résidence neuve (#407) ; par le mot de passe, elle part du compte déjà lu (#391) — la porte d'un mot de passe temporaire ou la barre du compte dès la première image ; `parDessus` : ce qui vient sur la résidence ouverte, jamais sur la porte (« Garder la session ? »). |
| `ColonneDeFiche`, `LocalColonneDeFiche`, `OccuperLaColonneDeFiche()` (`commun.miseenpage`) | `ColonneDeFiche`, `ListeEtFiche` | En fenêtre large, la colonne où va la fiche d'une liste, FOURNIE par la résidence. Une liste qui ouvre des fiches appelle `OccuperLaColonneDeFiche()` : sa page se tient à gauche (`largeurDeListe` : 360 dp, bornée 300–440, jamais plus de la moitié), la fiche à droite, « Aucune sélection » sinon ; une page sans liste (Kanban) garde toute la largeur et pousse sa fiche ; la fiche d'une liste quittée pour elle se tait, et revient avec la liste (`ListeDeLaFiche`, #817). Elle se sauve avec l'écran, pour sa reconstruction (langue changée, app fermée par le système). Fil, Mes affaires, Ma résidence, petites annonces, Courriels et Reporting de l'Espace CS (#69). |
| `Modifier.rangeeChoisie(nature, id)` | `.rangeeChoisie(élément)` | La carte dont la fiche est ouverte dans la colonne : soulignée, dite « sélectionnée ». |
| `LocalFicheParDessus` (`commun.miseenpage`), `PresentationNavigation.ficheACote(largeur, hauteur)` | `\.ficheParDessus`, `FicheParDessus` | En fenêtre large EN PORTRAIT (plus haute que large), la barre latérale reste mais la liste prend toute la page et pousse sa fiche par-dessus elle, avec un retour, comme au téléphone ; en paysage, la fiche se tient à côté. Le carnet garde ses deux pages. Décidé sur la forme de la fenêtre (la mesure de la résidence, que le clavier ne réduit pas), jamais sur l'appareil ; une fiche poussée depuis une liste revient à côté d'elle quand on tourne la tablette (#69, coprofirst-ios#308). |
| `FicheOuFeuille(nature, id, fermer) { … }` (`commun.miseenpage`) | `LienDeFiche`, `ListeEtFiche` | La fiche qu'une liste tient ELLE-MÊME (l'avis d'une question, l'annuaire du syndic, une annonce : aucune nature au registre). Si la liste occupe la colonne, son contenu s'ouvre à côté d'elle ; sinon il se compose sur place, dans sa feuille. `FeuillePleine` et `FeuilleResidence` s'y posent à plat (`PanneauDeColonne` : titre et actions en tête, ni « OK » ni voile, le geste « retour » referme) ; ce que la fiche ouvre à son tour reste une feuille. Une seule fiche à la fois : celle de la porte remplace celle de la liste, et l'inverse (#69). Passer de la colonne à la feuille la recompose ailleurs : la résidence attend pour cela la réponse d'un envoi parti (`dispositionTenue`, #823). |
| `rememberOuverture(session)`, `Visionneuse(ouverture)`, `Modifier.documentChoisi(cle)` (`commun.pieces`) | `DocumentView` | Ouvrir un document ou une pièce. Un écran qui pose `Visionneuse` montre DANS l'app ce qu'elle sait montrer (PDF page à page, image), avec « Partager » et « Ouvrir dans une autre app » : en feuille, ou à côté de la liste en fenêtre large (`FicheOuFeuille`) ; « Le document se télécharge. » d'abord — sauf un PDF que le serveur compose (`fichier(…, compose = true)`) : l'attente se voit sur le bouton, puis il s'ouvre (#721). Sans visionneuse, ou pour un autre type, la pièce part dans l'app de l'appareil. La clé d'une rangée : `Ouverture.cleDocument(id)`, `cleFichier(sous, cle)` (#274). |
| `PageEtColonneDeFiche(enColonne, page?, fiche?, coupe?, poussee?)`, `FicheEnColonne(titre, barre, aCote)` | `PageEtColonneDeFiche`, `\.dansLaColonneDeFiche` | La mise en page de la résidence : la page garde sa place dans l'arbre ; la fiche en colonne pose SON titre et ses actions dans sa colonne, la page garde la barre du haut. `coupe` (le carnet, #242) : la page s'arrête au pli, la fiche commence après. La fiche poussée (téléphone, portrait) s'y pose aussi, sans `page` : page et fiche gardent leur place, donc leur saisie et leur envoi, quand la fenêtre change (#817). Un écran ne les appelle pas. |
| `LocalJourDuCarnet` (`commun.miseenpage`) | — | Le jour ouvert dans le carnet d'un pliable (#242), `null` hors du carnet : le Fil y montre une journée par double page ; pincée, sa semaine (#286). Fourni par la résidence, gardé avec la page et dans le marque-page. |
| `LocalPageDuCarnet` (`commun.miseenpage`) | `SelectionGardable` | La page de « Ma résidence » ouverte en face de son sommaire, dans le carnet (#287) : sa clé (`rubrique.plans`, `onglet.carnet`), `null` hors du carnet (les onglets). Fournie par la résidence, gardée avec la page et dans le marque-page, par son nom. |
| `DoublePage(coupe?, gauche?, droite?)` (`commun.miseenpage`) | `ListeEtFiche` | Deux pages côte à côte : à la largeur d'une liste puis un filet, ou de part et d'autre du pli (`coupe`) ; `droite == null`, la gauche prend tout, à la même place dans l'arbre ; `gauche == null`, la droite de même. `PageEtColonneDeFiche` et la semaine du Fil (#286) s'y posent. |
| `BarreDuHaut` (`contexte.barre`) | `.toolbar` | Ce que l'écran affiché déclare dans la barre du haut : titre, sous-titre, actions — une déclaration de chaque à la fois, retirée quand l'écran se quitte. Un écran le passe aux trois appels ci-dessous, il ne l'écrit pas. |
| `ActionsDeBarre(contexte) { … }` | `.toolbar` | Les actions de la barre du haut, déclarées par l'écran affiché. |
| `TitreDeBarre(contexte.barre, titre)` | `.navigationTitle` | Le titre de la barre du haut, posé par l'écran affiché (le numéro d'une affaire poussée) ; retiré quand il le quitte. |
| `SousTitreDeBarre(contexte.barre, texte?)` | `.navigationSubtitle` | Le sous-titre, sous le titre (« 12 non lues ») ; `null` : aucun. Posé par l'écran affiché, retiré quand il le quitte — dans la barre de la résidence comme dans celle d'une `FeuillePleine` (repère `barre.sousTitre`). |
| `EnTeteDeBarre(titre, sousTitre?)` | — | Le titre (serif, annoncé comme titre) et le sous-titre d'une barre, tels que la résidence et `FeuillePleine` les affichent ; un écran ne l'appelle pas. |
| `contexte.ouvrir(Destination)`, `RegistreDesMenus.fiches`, `FicheDeMenu` | `parcours.suivre`, `Destination`, `Aiguillage` | La porte : ouvrir une page, la fiche d'un élément ou la cloche depuis un écran. |
| `LienDuSite.destination(chemin)`, `EcranResidence(lien, lienSuivi)` | `LienUniversel`, `suivreLeLienEnAttente` | Un lien d'application (#147) : son chemin → la `Destination` (le fil pour un chemin inconnu ; `null` pour la connexion), posée à l'ouverture de la résidence ou dans la résidence ouverte ; une page que le compte ne voit pas → le fil. L'adresse et la connexion sont l'affaire de l'entrée (#7). |

## Session — `fr.coprofirst.app.session`

| API | Rôle |
|---|---|
| `SessionOuverte.appeler { base, client -> … }` | LA porte des requêtes d'une résidence ouverte : le client généré, sur la session HTTP de l'hôte (cookies), hors du fil principal ; toute erreur en sort en `ErreurService`. |
| `ErreurService` (`ErreurService`) | `SessionExpiree`, `Introuvable`, `TropDEssais`, `Injoignable`, `Refus(phraseServie, statut)` (la phrase `detail` du serveur), `Inattendue`… `ErreurService.depuis(e)` ramène toute erreur à un cas. |
| `Installation`, `sousLePlancher` | La résidence : `nom`, `adresse`, `versionContrat`, `codePalette` ; un contrat gardé d'avant cette version de l'app est sous le plancher : l'entrée le relit (#724). |
| `VersionContrat`, `VersionContrat.PLANCHER`, `Installation.sert(version)` | La version du contrat servie, comparable ; le plancher est celui du client généré. Un geste plus récent que le plancher s'offre derrière une PORTE (une constante `VersionContrat` lue par `Installation.sert`) — aucune depuis le plancher v4.69.3 (#782) ; une porte que le plancher atteint est refusée (`InstallationTest`). |
| `Renouvellement` (`Renouvellement`) | LA porte du renouvellement (#13) : un 401 dans `appeler` (client généré, ou fichier protégé) renouvelle la session — un seul POST /auth/refresh à la fois par hôte — puis rejoue la requête une fois. Un écran n'a rien à faire : un renouvellement refusé sort en `SessionExpiree`. |
| `LecturesGardees`, `GarderLesLectures` (`LecturesGardees`, `GarderLesLectures`) | La consultation hors ligne (#28) : la porte, dans le client de chaque hôte, garde les lectures de la liste blanche (`LectureGardee`) et, en consultation, les sert et refuse tout le reste avant qu'il parte — `ErreurService.HorsLigne`. Un écran n'a rien à faire pour être relu hors ligne ; une page réservée par son public (`PageDeNavigation.reservee`) reçoit `SessionOuverte.sansGarderLesFichiers` : aucun fichier de `/uploads/` qu'elle montre ne se garde, un document servi par sa route, si (#873). |
| `CoffreDuCompte`, `SessionsGardees` (`CoffreDuCompte`, `Trousseau`) | Le courriel retenu (chiffré, Keystore) et la session gardée sous la biométrie : propres à l'entrée (`ParcoursEntree`) ; un écran de menu ne les emploie pas. |
| `CheminDuSite.affaires`, `.affaire(id)`, `.sondage(id)`, `.page(id)` (`session.audience`, `CheminDuSite`) | Le chemin, sur le site, d'une page du menu, d'une affaire ou d'un sondage, lu dans la table GÉNÉRÉE (`PagesParDefaut`) : la mesure d'audience, le lien « Voir sur le site » d'une affaire, le lien d'une entrée du carnet. Jamais `"/tickets…"` écrit à la main (`verifier-depot.sh`, #335). |
| `ReponseMesure.lue(moi)`, `TexteEtReponses(donnee, actif) { … }`, `QuestionMesure` (`session.audience`, `commun.audience`) | `AccordMesureView`, `Parcours+Mesure` | L'accord du compte à la mesure d'audience (#757) : `lue` est la seule lecture de `opt_out_telemetrie` et de `telemetrie_a_demander` (oui, non, « Non, anonyme » qui laisse partir les pages (#769), un « Non » d'avant ce texte qui ne compte rien, pas encore répondu — qui n'est pas un refus) ; la question et ses deux réponses de même apparence, dans la fenêtre d'ouverture (`FenetreMesure`) et au Profil. Le serveur dit quand la fenêtre s'ouvre et retient qu'on l'a fermée (`ParcoursResidence.fermerLaQuestion`, coprofirst#4255) ; elle revient à qui avait répondu avant « Non, anonyme », et « Plus tard » la remet. |

Un service :

```kotlin
interface ServiceProfil {
    suspend fun moi(): UserRead
}

class ServiceProfilApi(private val session: SessionOuverte) : ServiceProfil {
    override suspend fun moi() = session.appeler { base, client -> AuthApi(base, client).getAuthMe() }
}
```

## Écran — `fr.coprofirst.app.commun`

| Composant | Pendant iOS | Usage |
|---|---|---|
| `Chargement(charger, squelette, contenu)` | `Chargement` | Charger puis montrer : squelette estompé, puis contenu ; sur un échec, `MessageErreur` et « Réessayer ». `contenu(valeur, recharger)`. `cle` relance quand elle change. `hauteurAnimee = false` quand un lien vise un élément du contenu (`amenerSiVise`, #840). `Chargement(chargeur, …)` : d'un `rememberChargement` que l'appelant tient, qu'une recherche servie relance sans vider la liste (`relire`, #833). |
| `ListeDOnglet(contexte, espacement?, etat?) { … }` (ou `ListeDOnglet(entete, espacement?) { … }` pour une page qui garde sa mise en page, son en-tête par `EnteteDeListe`, #696), `blocDOnglet(cle) { … }`, `lignesDOnglet(liste, cle) { … }`, `chargementDOnglet(chargeur, squelette, cle?) { … }` (`cle` : quand l'onglet a plusieurs lectures), `rememberListeRetrouvee(prete)` (l'`etat` d'une liste qu'on quitte par `visiter` : elle se retrouve où elle était, son contenu relu, #660) (`commun.onglets`) ; `rememberChargement(charger, cle)`, `Chargeur`, `EtatChargement` (en cours, prêt, échec), `SqueletteEstompe` | `LazyVStack` dans `CadreAOnglets` | La liste paresseuse d'un onglet dont la liste croît avec la résidence (#539) : seules les lignes visibles se composent. L'onglet s'inscrit dans `PageAOnglets(enListe = setOf("…"))` ; le cadre ne le fait plus défiler et lui passe sa barre et son descriptif (`ContexteOnglet.entete`), premier élément de la liste. Un bloc (filtres, état vide, renvoi au site) et chaque ligne, à sa clé, sont des éléments, dans la largeur de lecture et les marges du cadre ; `chargementDOnglet` rend chaque état d'un `rememberChargement` (le chargeur de `Chargement`) en élément. Ce qu'une ligne doit garder vit au-dessus de la liste. |
| `MessageErreur(erreur, reessayer?)` | `MessageErreur` | Une erreur en une phrase (celle du serveur s'il en donne une), sur `dangerFond`, annoncée au lecteur d'écran ; « Réessayer » à côté tant que la phrase garde de quoi se lire, dessous sinon (#799). |
| `MessageErreur(texte, geste?, reessayer?)` | `MessageErreur(texte:)` | La même, pour une phrase que l'écran compose (« 500 notifications sur 1200 ont été supprimées ; … » puis la raison) : même mise en forme, même « Réessayer » — ou le nom de `geste` quand réessayer ne suffit pas (« Ouvrir les réglages », #818). La version `erreur` passe par elle. |
| `ErreurService.phrase()` | `.phrase` | La phrase d'une erreur, en `@Composable`. |
| `Modifier.cliquable(action, onClick)` | — | Une rangée qui s'ouvre d'un toucher : rôle de bouton, et ce qu'elle fait dit au lecteur d'écran (« Ouvrir la fiche »). Un `clickable` nu ne le dit pas ; un `clickable(onClickLabel = …)` écrit ailleurs est refusé (`verifier-depot.sh`, #335). |
| `EtatVide(titre, icone?, explication?)` | `ContentUnavailableView` | Une liste vide, dite. |
| `commun.texte.ReplisServis` : `ETAT`, `STATUT`, `ROLE`, `TYPE`, `CATEGORIE`, `VALEUR` | `ReplisServis` | La phrase d'une valeur SERVIE que l'app ne connaît pas encore (« État à voir sur le site »…, #430) : une table de libellés la rend au lieu de la clé — jamais `table[code] ?: code` ni `LibelleTeinte.brut(code)` (`scripts/test_replis_servis.py`). |
| `commun.texte.phraseEnGras(phrase, valeur, couleur?)` | `PhraseBalisee` | Une phrase d'UNE ressource dont la valeur insérée se montre en gras : la phrase reste entière (#565). « Reclassé, il sera lu par : **Tous les résidents**. », le souhait d'une demande de profil. |
| `commun.texte.Separateur` : `point`, `tiret`, `fleche` | `Separateur` | Les séparateurs du site (` · `, ` — `, ` → `), GÉNÉRÉS depuis `separateurs` : une espace sécable avant, insécable après — la ligne se coupe devant, jamais après (#117). Jamais recopiés : `joinToString(Separateur.point)`, `"$a${Separateur.tiret}$b"`. Une ressource ne lit pas une constante : elle écrit ` ·\u00A0`, et `verifier_separateurs.py` la confronte à la table (divergence d'Android). |
| `commun.fil` : `CarteDuFil(element, session?, trouve?)`, `ElementDuFil`, `MetaDuFil`, `TextesFil`, `ApercuDuFil.elements()` | `CarteDuFil`, `Apercu.fil` | La carte d'un élément du fil et son modèle, hors du menu Fil (#153) : le fil la pose, et « En savoir plus » montre trois cartes du fil inventé (`ApercuDuFil`), sans session ni toucher. `trouve` (`DossierTrouve`, lu par `dossiersTrouves(terme)`) : dans une recherche, où le mot est trouvé et le passage (#835). |
| `commun.fil` : `Chronologie.quand(jour, maintenant)` | — | Aujourd'hui, hier ou avant, au jour de Paris : l'en-tête d'un jour du fil et les sections des notifications (#739). |
| `LocalHorsLigne` → `EtatHorsLigne(consultation, enLigne)` | `Parcours.consultation`, `Reseau.enLigne` | Le hors ligne de l'espace ouvert (#158), posé une fois par `EspaceHorsLigne` : un écran le lit, il ne le reçoit pas. Hors de l'espace (tests, aperçus) : en ligne. |
| `LocalSaisieAffaire` | `ouverteAJour.profil.saisieAffaire` | La saisie d'une affaire du compte (`saisie_affaire_effective`), posée par la résidence ouverte et relue avec les droits (#178) ; `null` hors d'elle. « Nouvelle affaire » et « Modifier » la lisent (`FormeDeSaisie`). |
| `PageHorsLigne { … }`, `BandeauHorsLigne()` | `BandeauHorsLigne` | Une page qui dit le hors ligne sous sa barre — Fil, Dossiers, Annuaire, Profil, Ma résidence, la fiche d'une affaire. Le bandeau décide seul de paraître ; repère `horsligne.bandeau`. |
| `BandeauSousLaBarre(icone, texte, detail?, repere, modifier?, fond?, encre?)`, `BandeauInstallationSuspendue(installation)` | `BandeauInstallation` | Un bandeau sous la barre, lu d'une annonce : le hors ligne l'emploie ; l'installation suspendue (Registre R6, #233) le pose sur chaque page de la résidence et dès la connexion — rien hors suspension (`Installation.suspendue`, `installation_suspendue` = « 1 »). Repère `bandeau.installation`. |
| `gesteEnLigne(actif)` → `GesteEnLigne(actif, modifier)` | `.gesteEnLigne()` | UN contrôle qui agit sur le serveur : il prend `actif` pour son `enabled` et `modifier` sur lui-même — en consultation, désactivé, en place, et le lecteur d'écran dit pourquoi. Jamais `if (horsLigne)`. `BoutonsFeuille` et le geste de `FeuilleProfil` l'appliquent d'office. |
| `Actualisable(enCours, actualiser, modifier?) { … }` | `.actualisable` | Un écran qu'on tire pour actualiser, et que Ctrl+R actualise au clavier d'une tablette : le seul `PullToRefreshBox` de l'app (`verifier-depot.sh`). Avec une liste et sa fiche côte à côte, Ctrl+R actualise les deux (#69). |
| `relireEnVue(etat, enCours, relire)` (`ViewModel`) | `.refreshable` | La relecture tirée d'un modèle de vue (le fil, la cloche) : `enCours(true)` tant qu'elle dure, l'échec posé par `relire` ; le seul `rafraichissement = true` de l'app (`verifier-depot.sh`, #541). |
| `ReglagesPreferences(contexte, fichier)`, `.chaine(cle)` → `ChaineGardee` | `UserDefaults` | Les préférences privées de l'appareil, un fichier par usage, exclues de toute sauvegarde ; une valeur seule par `chaine` (thème, résidences connues). Les seules ouvertes hors des coffres chiffrés (`verifier-depot.sh`, #541). |
| `RaccourciClavier(raccourci, actif?) { action }`, `Raccourci` (`commun.clavier`) | `.keyboardShortcut` | Un raccourci du clavier matériel offert tant que l'écran est composé : Ctrl+N « Nouvelle affaire » (Mes affaires, tant que le « + » est actif), Ctrl+R « Actualiser » (par `Actualisable`), Ctrl+F « Rechercher » (par `ChampRecherche`, la dernière recherche inscrite seule, comme ⌘F de l'iOS ; rien dans une feuille, fenêtre à part : divergence déclarée dans `Raccourci`, coprofirst-ios#223). L'activité le reçoit sans demander de focus (`onKeyShortcut`) et le montre dans la liste du système (Meta + /). Ctrl au lieu de ⌘ : la touche d'Android (#69). |
| `EnTeteDepliable(ouvert, action, basculer, modifier?, teinte?) { … }` | `DisclosureGroup` | L'en-tête d'un bloc replié : son contenu, puis le chevron ; un toucher bascule ; le lecteur d'écran dit ce qu'il fera (`action`) et l'état, « Déplié » ou « Replié ». Le contenu se montre dessous, dans `AnimatedVisibility(ouvert)` — FAQ, archives de la Communauté, inventaire d'un bail, écarts du parc. |
| `EnTeteQuiSeMontre(ouvert, action, basculer, repere) { … }`, `Modifier.amenerSiVise(vise, vu)` | — | L'en-tête dépliable d'une carte (`EnTeteDepliable`) qui s'amène à l'écran quand elle s'ouvre : un bail (#810), une clé ou un matériel (#814), une rubrique de Ma résidence (#840). `amenerSiVise` : ce qu'un lien vise s'amène à l'écran dès qu'il paraît, une fois, puis `vu` le fait oublier. |
| `ouvertOuSeul(liste, choix, replie) { element, choix -> … }`, `EtatAccordeon(choisi?, replie?)`, `accordeonDOnglet(blocs, ouvert, etat, liste, cleDeLigne) { … }`, `BlocPliable(cle, lignes) { ouvert, basculer -> … }` (`commun.onglets`), `LazyListState.garderSousLeDoigt(cle, retires)` | — | L'accordéon : l'élément choisi, sinon le seul de sa liste, qui s'ouvre sans geste (baux #810, porteurs du parc #832, types de matériel #831). Quand un bloc déplié tient en plusieurs éléments d'une liste paresseuse, `garderSousLeDoigt`, dans le geste, laisse en place l'en-tête touché pendant que le voisin se replie au-dessus. Dans un onglet, `accordeonDOnglet` compose les en-têtes et les lignes du bloc ouvert, et garde l'en-tête lui-même ; `EtatAccordeon` retient le bloc choisi et « replié à la main », que `autreListe` oublie quand un filtre change ; `ouvrir` déplie ce qu'un lien vise, `Saver` le garde. |
| `Carte(ouvrir?, action?) { … }` | `Carte` | La surface d'une carte : `surface`, filet `border`, sans ombre ; touchable si `ouvrir`. |
| `LogoResidence(installation?, modifier)`, `LocalLogos` | `LogoResidence` | Le logo de la résidence (GET /config/logo.png, l'adresse tirée de la configuration générée ; la variante sombre au thème sombre), sinon celui de CoproFirst ; une tuile pendant la première lecture ; lu une fois par lancement (`LogosEnMemoire`). Décoratif. Un test pose ses logos par `LocalLogos` (#137). |
| `Section(titre?, modifier?, note?, enRetrait?) { … }` | `Section` | Une section groupée : son libellé (intitulé du lecteur d'écran), sa carte, sa note, aux mêmes bords gauche et droit (#797) ; à la marge de l'écran (`enRetrait = false` dans une page déjà en retrait). Profil, À propos, la feuille « Résidences » (#138). |
| `Nom(nom, modifier?)`, `Precision(texte, modifier?)`, `TexteCourant(texte, modifier?)`, `Note(texte, modifier?, couleur?, fort?)` | `.headline`, `.subheadline`, `.body`, `.footnote` | Un texte par RÔLE dans une carte (#797) : le nom d'une personne, d'une résidence, d'un appareil ; ce qui le précise ; une phrase à lire ou le libellé d'une case ; une phrase discrète. Le Profil n'écrit aucun style sur place (`scripts/test_styles_profil.py`). |
| `LigneValeur(libelle, valeur, modifier?)` | `LabeledContent` | Une valeur et son libellé : chacun à son bord, la valeur, sélectionnable, dessous quand la place manque (#797). Profil, `NomDeLaSaisie`. |
| `AuxDeuxBords(modifier?, ecart?, contenu)` | `RangeeAGeste` | Deux éléments, chacun à son bord, le second dessous quand la place manque : `LigneValeur`, « Ne plus masquer », les lignes d'À propos (#799). |
| `CorpsDeFormulaire(titre, repereTitre, modifier?) { … }` | `Form` | Le corps d'une feuille du Profil et d'une porte de la résidence : son titre, puis ses groupes ; il tient seul la marge et l'écart des groupes, à la largeur de lecture (#797). |
| `PastilleTeinte(libelle, badge, compacte?, icone?)`, `LibelleTeinte`, `pleine(badge, couleurs)` | `PastilleTeinte` | Une pastille d'état : la classe `badge-*` du site → couleurs de la charte ; `LibelleTeinte.brut(ReplisServis.…)` pour une valeur servie inconnue, en gris et neutre : ni la teinte ni la catégorie d'une autre (#446). `pleine` : la teinte pleine de la classe, fond d'un état choisi. |
| `PastilleSuites(nombre, teinte)`, `suitesEnClair(nombre)` | — | Le nombre de suites SERVI d'un dossier sur sa carte repliée (le composant SuitesGouttiere du site, coprofirst#3853) : horloge, nombre en gras, mot accordé, sur une ligne, à la teinte de la carte ; rien à zéro. La carte du fil (sous l'échéance) et celle d'un dossier (sur la ligne de la date) ; `suitesEnClair` l'ajoute à la phrase de la carte. |
| `PastilleMain(main)`, `PastillePrestataires(main)`, `mainEnClair(main)`, `MainDuDossier.servie(…)` | — | Qui a la main sur un dossier, SERVI (`a_la_main`, `prestataires_en_main`, contrat 4.17.0, #714 ; le composant MainGouttiere du site) : le mot court en capsule au bout de la gouttière, dans la teinte de l'état (« Fusionné » pour un dossier absorbé), et les prestataires sur la dernière ligne. Une actualité sans suivi : rien. La carte du fil et celle d'un dossier ; une carte qu'on vient de déplacer au Kanban (`null`) dit son état d'ici la prochaine lecture. |
| `PastilleStandBy(reprise)`, `standByEnClair(reprise)` | — | Un dossier en stand-by, « Stand-by jusqu’au 15 janv. 2027 », en gris, avec l'icône de pause : le jour est SERVI (`stand_by_reprise`, contrat 4.40.0, #778), rien hors d'une pause. La carte du fil, celle d'un dossier (après le lieu) et sa fiche ; `standByEnClair` l'ajoute à la phrase du lecteur d'écran |
| `PastilleStatut(statut, libelle, compacte?)` | `PastilleStatut` | Le statut d'une affaire : la teinte par son code (`StatutsAffaire.pastilles`, générée de `statutsTicket`), le libellé servi, dit « Statut : … » — Mes affaires, Reporting de l'Espace CS, fil (#92). |
| `ListeDeConstats(constats, modifier?)`, `ConstatServi`, `Constat.lu()`, `LibellesConstats`, `citation(lots, objets)` (`commun.constats`) | — | Des constats servis (`ConstatsLots.svelte`), ce qui bloque d'abord : la gravité en pastille (`TablesConstats`, générée de `gravitesConstat` ; inconnue, `ReplisServis.VALEUR`), le message servi, puis tout ce qu'il cite (« Lots 12, 21 », comme l'iOS ; le site s'arrête à douze), et les objets sans lot qui suivent (« Lot 105 · télécommande TC-0003 », `objets`, contrat 3.15.0, #609). Les constats d'un lot (« Mes lots & accès ») et les écarts du parc (Espace CS, coprofirst#3702). |
| `BoutonPlein(libelle, actif?, enCours?)` | `.plein` | Le bouton principal (`primaryPlein`), toute la largeur ; `libelle` est une ressource, ou un texte déjà composé (« Reclasser en « Question » »). Le `Button` de Material ne s'écrit que dans `Boutons.kt`. |
| `BoutonPleinDestructif(libelle, actif?, enCours?, icone?)` | `Button(role: .destructive)` plein | Le bouton plein d'un geste définitif : fond `dangerPlein`, texte `surPlein`, `icone` avant le libellé ; à la largeur de son libellé (l'écran le place). « Supprimer (3) » des notifications. |
| `MotsCites(texte, style?, couleur?)` | — | Les mots de quelqu'un, pas ceux de l'app : un filet à gauche, retours à la ligne gardés — la réponse libre d'un sondage, le commentaire laissé sur un bail (#716). |
| `BoutonContour(libelle, actif?, enCours?, retenu?)` | `.contour` | Le bouton secondaire ; `libelle`, comme le principal, une ressource ou un texte composé ; `actif` l'éteint le temps d'un envoi, `enCours` y montre l'attente du principal, `retenu` coche un choix donné (les réponses à la mesure d'audience, #757). |
| `BoutonDeCarte(libelle, modifier?, principal?, actif?, enCours?)` | — | Un geste d'une carte, à la largeur de son libellé, côte à côte dans `FlowCapsules(espace = 8.dp)` : plein (`primaryPlein`) s'il est LE geste attendu (`principal`, un seul par carte), bordé sinon ; `enCours` montre l'attente là où l'on a touché (#814). |
| `EncartAvertissement(modifier?) { … }` | `EncartAvertissement` | Un encart d'avertissement (`EncartAvertissement.svelte`) : toute la largeur, fond et filet `warning`, le contenu en colonne, son texte en `warningTexte`. L'alerte du carnet, la proposition de reclassement d'un dossier Bug. |
| `Roles.statut(v)`, `Roles.role(v)`, `Roles.statutAbrege(v)` | `RolesUtilisateur.libelleStatut` | Le libellé et la pastille (`LibelleTeinte`) d'un statut ou d'un rôle servi, depuis les tables générées ; une clé inconnue se dit par la phrase de repli (`ReplisServis.STATUT`, `ROLE`), en gris. |
| `Roles.affiches(statut, roles)`, `Roles.demandables` | `ProfilResidence.rolesAffiches` | Les pastilles d'un compte (statut, puis rôles mis en avant) ; les statuts qu'un compte peut demander. |
| `ConfirmationDeSortie(geste, sortie, fermer)`, `GesteDeSortie` | `confirmationDeSortie` | La confirmation de « Se déconnecter » / « Oublier toutes les résidences » (repère `sortie.confirmer`). |
| `Apparence` | Profil › Apparence | Le thème de l'appareil : `choix` (`auto`, `clair`, `sombre`), `options` (`OPTIONS_THEME`), `choisir(v)` — appliqué à la racine, icônes du système comprises (#823). |
| `LangueAppliquee` : `choixParle(choix)`, `effective(choix, appareil)`, `deLAppareil(configuration)`, `change(affiche, configuration)`, `garder`, `envelopper` (`:partage-android`) | `Langue.effective` | La langue de l'interface (#470) : le choix du compte s'il est une langue parlée, sinon celle de l'appareil (« Automatique », #479), sinon le français ; appliquée à la racine (`LangueDuCompte` pour le compte, `ActiviteAccueil` pour l'appareil), un envoi parti d'abord (#823), lue par Profil › Langue pour cocher son choix. `LangueDeLInterface` la donne aux formats et à l'en-tête `Accept-Language` de `ClientHttp`. |
| `Pastille(libelle, retenue, compte?, role?, teinte?) { … }` | `Pastille` | Une pastille de filtre (ou d'onglet, `role = Role.Tab`) : retenue, fond plein (`primaryPlein`, ou `teinte` pour un ÉTAT choisi : `pleine(badge, couleurs)`, comme le `BoutonEtat` de l'iOS) ; sinon surface et filet. Le `compte` ne paraît que sur la retenue. Dite « sélectionnée » au lecteur d'écran. |
| `RangeeDefilante(modifier?, marges?) { … }`, `Modifier.retenueDansLaRangee(retenue)` | `RangeeDePastilles` | La rangée de pastilles qui défile de côté (#787), la seule (`verifier-depot.sh`) : filtres, onglets (`BarreOnglets`), choix. Elle s'efface au bord où il reste des pastilles, sur tout fond, et ramène à l'écran la retenue quand elle change, quand la largeur change et au retour sur la page. `Pastille` se signale d'elle-même ; un autre élément par `retenueDansLaRangee`. |
| `ReponseADeux(oui, non, reponse?, repere, modifier?) { … }` | — | Deux réponses opposées, sans réponse d'avance (`null`), en deux `Pastille` : « Oui » ou « Non » de la fiche d'arrivée, « Garder » ou « Retirer » de la revue des moyens d'entrer (#758). |
| `PastilleDeroulante(options, choisie, tous, modifier?, court?) { choisir }` | — (`PastilleDeroulante.svelte` du site) | Un filtre à un seul choix qui se déroule : « Tous… » (`tous`, qui rend `null`), puis les `options` (valeur → libellé). Retenue, elle nomme le choix, par `court` quand son libellé est long (#661). |
| `ChampRecherche(texte, changer, indication, repere)` | `ChampRecherche` | Le champ de recherche d'une liste, DANS la page (pas dans la barre) : loupe, indication (deux lignes au plus), croix « Effacer la recherche ». Le filtre : `Recherche.contientTousLesMots`. |
| `BilanRecherche(texte)` | — | La ligne qui suit une recherche : ce qu'elle a trouvé, annoncé au lecteur d'écran (#833). |
| `RechercheServie(demander)`, `chercher(frappe)`, `reponse`, `enCours` | — | La recherche SERVIE des dossiers, à la frappe : le seuil du contrat, l'attente de la fin du mot, la dernière réponse seule, un refus gardé à part des résultats (#835). |
| `ChoixDansUneListe(libelle, options, choisi, repere, mots) { choisir }`, `OptionDeListe(id, texte, aussi?)`, `MotsDeListe(…)` | `Picker` « navigationLink » | Le choix d'un élément dans une longue liste, qu'on cherche : une personne, un prestataire. La délégation (`ChoixResident`) et « Confier à… » d'une clé (#814). `aussi` se cherche, et se montre sous les lignes de même texte : le courriel de deux homonymes (#818). |
| `ConfirmationDeGeste(titre, texte?, libelle, repere?, fermer, danger?, auServeur?, renoncer?) { confirmer }` | `.alert` | La confirmation d'un geste (#531) : la question, ce qu'elle engage, le verbe (rouge s'il détruit) et un seul « Annuler » ; confirmer ferme puis agit. Le verbe prend `gesteEnLigne` d'office (`auServeur = false` pour un geste local : se déconnecter, oublier). Le seul `AlertDialog(` d'une confirmation (`verifier-depot.sh`). |
| `ConfirmationDAbandon(titre, repere, fermer) { abandonner }` | `.alert` | Quitter une saisie entamée (#814) : « Abandonner la saisie » ou « Continuer la saisie », par `ConfirmationDeGeste` ; la feuille se retient par `rememberEtatDeFeuille(retenue)`. |
| `FeuilleDeSaisie(envoi, etat, titre, fermer, modifier?, actionTitre?, piedFixe?, interruptible?) { … }` | `.sheet` + `NavigationStack` | La feuille d'une saisie qui envoie (#530) : sur le fond de l'app, une colonne qui défile (marge `Mise.marge`, 16 dp sous le pied, `Mise.ecart` entre les champs), le titre annoncé comme tel, l'échec du dernier envoi, puis les champs et le pied. Le clavier et la barre de navigation sont les encarts que la feuille pose d'office : aucun `imePadding`. Fermer n'agit pas pendant un envoi. Le seul `ModalBottomSheet(` d'une feuille qui envoie (`verifier-depot.sh`). `piedFixe` : ce qui reste visible au bas pendant que le reste défile (les réponses de la mesure d'audience). `interruptible` : fermer pendant l'envoi l'arrête, et l'écran dit lui-même l'échec (la photo de profil, #798). |
| `BoutonsFeuille(envoi, repere, annuler, libelle?, actif?, enCours?, interruptible?) { envoyer }` | `BoutonsFeuille` | Le pied d'une feuille de saisie : « Enregistrer » (ou `libelle`) en `BoutonPlein`, « Enregistrement… » pendant l'envoi, puis « Annuler », grisé pendant l'envoi (#504) — sauf `interruptible`, où il l'arrête (#798). `enCours` : le libellé de l'attente. |
| `ChampSecret(valeur, libelle, repere, modifier?, actif?, valider?) { … }` | `SecureField` | La saisie d'un mot de passe : masqué, au clavier des mots de passe, sans correction ; `valider` est la touche « OK » (#758). La connexion a le sien, qui se révèle. |
| `ChampDate(libelle, date?, repere, minimum?, maximum?, vide?, effacer?) { choisir }`, `CalendrierDeSaisie(date?, minimum?, maximum?, choisir, fermer)` | `DatePicker` | Une date saisie (#636) : son libellé et le jour, dessous quand la place manque (`vide` sans date, « Aucune » d'office) qui s'ouvre dans le calendrier ; `minimum` et `maximum` sont le premier et le dernier jour permis ; `effacer` pose « Effacer » à une date facultative (#667). Le calendrier compte en minuit UTC : il s'écrit une fois, ici. |
| `String.nulSiVide()` | — | Une saisie vide part à `null`, rognée : le site fait de même (#636). Aucun envoi ne recopie `trim().ifEmpty { null }`. |
| `rememberEnvoi()` → `Envoi` : `lancer(effacer?, echec?) { action }`, `interrompre()`, `oublier()`, `enCours`, `erreur` | — (l'iOS l'écrit dans chaque feuille, `envoyer()` privé) | La machine d'envoi d'un geste au serveur (#324) : un envoi à la fois (le drapeau se lève avant de partir), `action` = la suite du succès dans l'ordre de l'écran (appel, avis, fermeture), l'`ErreurService` gardée jusqu'au succès (`effacer` : dès le départ), `echec` pour la dire autrement (avis, phrase partagée, haptique) ; le drapeau rendu quoi qu'il arrive. `interrompre()` arrête l'envoi parti, sans erreur à dire, et attend sa fin : son `action` passe alors par `SessionOuverte.appelerInterruptible` (#798). Une feuille, un `Envoi`, jamais partagé : l'envoi de l'une retiendrait l'autre, et y montrerait son échec. `oublier()` : une feuille dont l'envoi est tenu par l'écran l'appelle en se fermant, sinon son échec l'attend à la réouverture (#812). L'envoi vit avec l'écran, que ni la rotation, ni le pli, ni le thème, ni la taille du texte ne recréent (`configChanges` du manifeste, #817) ; seule la langue le fait, une fois la réponse venue et lue (`apresLesEnvois`, #823). Tablette et pliable : ce que tourner déplacerait (une fiche que sa liste tient, la liste d'à côté, une page du carnet) garde sa place jusqu'à la réponse, puis le temps de la lire (`dispositionTenue`, #823) ; toute écriture du client HTTP compte (`EnvoisEnVol`), un écran n'a rien à faire ; seules n'y comptent pas celles que l'app envoie d'elle-même (mesure d'audience, renouvellement de session, appareil et montre, alerte ouverte marquée lue, aperçus d'une saisie), nommées dans `EnvoisAutomatiques`. Avec `BoutonsFeuille(envoi.enCours, …)`, `BoutonPlein(enCours = envoi.enCours)`, le geste d'une feuille du profil. Le drapeau recopié est refusé (`verifier-depot.sh`). |
| `rememberEtatDeFeuille(enCours, retenue?)` → `SheetState` | `.interactiveDismissDisabled(envoi)` | L'état d'une feuille qui envoie (#504) : ni le glissé ni le toucher hors d'elle ne la ferment tant que son geste tourne (son `onDismissRequest` attend aussi, `if (!envoi.enCours)`) — fermée, elle annulerait le geste sans rien dire. `retenue` : la fermer se confirme ailleurs (une saisie entamée). Toute feuille d'envoi la prend, au lieu de `rememberModalBottomSheetState` ; `FeuillePleine(…, enCours)` la prend pour l'écran qu'elle porte (« OK » grisé, #506). |
| `GestesParElement<K>` (`gestesParElement()`) : `enCours`, `geste(cle) { faire }` | `enCours: Int?` de chaque file (`OngletATraiter`, `EtatUtilisateursAdmin`, `DelegationsView`) | Le geste tenu par élément (#378) : la clé de la carte posée le temps du geste, rendue quoi qu'il arrive ; seule sa carte attend, les autres restent actives, comme l'iOS. La valeur et l'exception remontent telles quelles. Un état de file la porte par délégation (`: GestesParElement<Int> by gestesParElement()`), un écran par `remember { gestesParElement<Int>() }`. La clé recopiée est refusée (`verifier-depot.sh`), sauf `Ouverture` (commun/pieces), une autre machine. |
| `FlowCapsules(espace?) { … }` | `FlowCapsules`, `FlowEtiquettes` | Des `PastilleTeinte(…, compacte = true)` côte à côte, qui passent à la ligne au bord (6 dp) ; `espace = 8.dp` pour des `Pastille` touchables. |
| `Chiffre(valeur, libelle, modifier?, alerte?, style?, repere?)`, `AlerteChiffre` | `CompteurFile`, `Chiffre` | Un chiffre (`kpi-card` du site) : la valeur (`FormatsDuSite.nombre`) et ce qu'elle compte ; `alerte` le teinte — `Avertissement` (orange, une file à traiter), `Danger` (rouge, un retard). Les compteurs de la file de travail et du Reporting. |
| `RangeeDeChiffres { m -> … }`, `GRANDE_ECHELLE` | `ViewThatFits` | Des chiffres côte à côte, de même largeur (`m` : leur `Modifier`) ; l'un sous l'autre dès l'échelle de texte `GRANDE_ECHELLE` (1,5 : les tailles d'accessibilité de l'iOS), que suit aussi tout ce qui va côte à côte. |
| `Intertitre(titre, modifier?, ecartAuDessus?)` | `Intertitre` | Le titre d'une section d'une fiche ou d'un onglet, en serif, son compte dans le texte (« 🏢 Lots possédés (3) ») ; annoncé comme titre. `ecartAuDessus` : 8 dp par défaut, 0 en tête d'un bloc déjà espacé (Administration, Espace CS). |
| `TitreDeBloc(titre, modifier?, intro?)` | `.font(.headline)`, `.isHeader` | Le titre d'un bloc dans une page, d'un cran sous l'intertitre (sans serif), annoncé comme titre, et son introduction en sourd : l'avis sur le règlement, les renouvellements. Un titre de section ne s'écrit pas ailleurs (`verifier-depot.sh`, #323). |
| `LigneFiche(libelle, valeur)` | `LigneFiche` | Une ligne « libellé — valeur » (le `<dl>` du site), lue d'un bloc ; la valeur, sélectionnable, passe dessous quand la place manque. `LigneFiche(libelle) { … }` : la même ligne, dont la valeur est un lien, une pastille ou plusieurs lignes (#661). |
| `LigneDeChoix(libelle, modifier) { contrôle }`, `LigneACocher(libelle, cochee, modifier?, changer)`, `Choix(libelle, retenu, choisir)` | `LigneACocher` | Une ligne de choix, de la hauteur d'une cible, touchée sur toute sa largeur : la pastille ou la case, puis son libellé. |
| `RenvoiAuSite(texte, lien, repere)` | `RenvoiAuSite` | Ce qu'un onglet laisse au site : une phrase, et le lien vers la page du site qui le porte (`OngletsSurLeSite.lien`). Le Paramétrage et l'Espace CS l'emploient (#661). |
| `NoteEnCarte(texte, titre?, icone?)` | `NoteAcces` | Une note ou un état vide en ligne, dans une `Carte` : icône, titre facultatif, texte sourd. |
| `LigneSousLeBadge(icone, texte, couleur, modifier?, ditIcone?, alignement?)`, `NoteDuConseil(note, modifier?)` (`commun.acces`) | — | Une ligne sous un badge (Vigik, télécommande) : icône sourde, puis le texte (`String` ou `AnnotatedString`) ; `ditIcone` la nomme au lecteur d'écran. Commune à l'onglet Badges du conseil et à Mes lots & accès. `NoteDuConseil` : la note du conseil pour l'occupant (`LigneNoteAcces.svelte`, coprofirst#3849), « Note du conseil syndical : » en gras, lue d'un bloc. |
| `Libelle(texte, modifier?, couleur?, fort?)` | `.styleLibelle()` | Le libellé en petites capitales, sourd : titre d'une section (`Modifier.semantics { heading() }` en `modifier`) ou libellé d'un champ. Le seul emploi de `Typo.libelle()` (`verifier-depot.sh`). `couleur`, `fort` : l'étoile d'un champ requis. |

⚠️ Divergence déclarée : `BoutonsFeuille` est au pied de la feuille, sous le pouce — l'iOS
les pose dans la barre de la feuille ; une feuille d'Android n'en a pas.

Exemple :

```kotlin
@Composable
fun EcranProfil(service: ServiceProfil) {
    Chargement(
        charger = { service.moi() },
        squelette = { Carte { Text("Prénom Nom") } },
    ) { moi, recharger ->
        Carte { Text(FormatsDuSite.nomServi(moi.nomAffiche)) }
    }
}
```

## Serveur simulé — `tests-reseau-communs/…/commun/ReponsesSimulees.kt` (tests JVM des deux apps, tests d'interface du téléphone, #532)

Une réponse du serveur simulé s'écrit une fois : `reponseJson(code, corps, en-têtes…)` (corps `""` :
aucun, pour un 204), `serveur.repondre(code, corps, en-têtes…)` la met en file, et
`repartiteur(requete) { méthode, chemin, corps -> code to corps }` sert un menu par route — celui
d'une résidence simulée (`ResidenceSimulee::repondre`), commun au test JVM et au test d'interface.
`scripts/test_reponses_simulees.py` refuse une réponse JSON ou une aide `repondre` écrite ailleurs.

## Tests d'interface — `tests-interface-communs/…/commun/Gestes.kt` (téléphone et montre, #216)

Chaque écran a ses tests d'interface (`app/src/androidTest`, serveur local, repères = les
identifiants d'accessibilité de l'iOS). Trois règles, tenues par `verifier-depot.sh` :

- **Toucher par le geste commun**, jamais `performClick()` (refusé) : `ecran.toucherTag(repère)`,
  `ecran.toucherTexte(texte)`, `ecran.toucherDescription(description)`, ou `noeud.toucher()`.
  Le geste ferme le clavier, attend le nœud composé et placé (une ligne de liste paresseuse se
  fait venir), fait défiler chaque conteneur de l'extérieur vers l'intérieur, attend le nœud
  immobile, vérifie qu'il est affiché, puis touche. `ecran.amenerTag(repère)` amène sans toucher.
  Un échec dit où était le nœud.
- **Règle v2** : `androidx.compose.ui.test.junit4.v2.createComposeRule` (effets au fil
  principal) ; la v1 est refusée.
- **Ce qui se lit d'un bloc se cherche par sa description** : un composant qui remplace la
  sémantique de son texte (`EtiquetteLieu` : « Lieu : … » ; une carte du fil) ne répond pas à
  `hasText` — `hasTestTag(repère) and hasContentDescription(…, substring = true)` (#129).

Deux gestes de plus, partagés : `ecran.attendreTexte(texte)` (un texte affiché, au délai
commun) et `ecran.entrerDansLaResidence(adresse, nom) { … }` (`entree/EntreeDeTest.kt` : de
l'accueil à la connexion ; le bloc sert les réponses de la connexion mises en file).

Le bilan de la CI (job « Interface ») nomme dans le journal les tests en échec et les cinq
plus lents, en regard du délai commun (`DELAI_GESTE_MS`, 10 s). Au poste :
`bash scripts/tests-interface.sh [classe]` (une seule tâche lourde à la fois).

## Charte — `fr.coprofirst.app.charte`, `ThemeCoproFirst`

| API | Rôle |
|---|---|
| `LocalCouleurs.current` | Les couleurs de la palette en cours (clair ou sombre) : `primary`, `text`, `textMuted`, `surface`, `border`, `danger`, `successFond`… — un jeton de la charte chacune, générées depuis coprofirst. |
| `MaterialTheme.colorScheme` | Les rôles de Material, TOUS tirés des mêmes jetons (`ThemeCoproFirst`, tenu par `ThemeCoproFirstTest`, #799). |
| `Mise.rayon`, `Mise.marge`, `Mise.cible`, `Mise.ecart`, `Mise.serre`, `Mise.proche`, `Mise.groupe`, `Mise.mosaique`, `Mise.mosaiqueCompacte`, `Mise.vignette` | Les mesures communes (`Mise`), PROPRES À L'APP, chacune déclarée dans `MesuresTest` (raison, date). Cible tactile : 48 dp (règle d'Android). |
| `Modifier.largeurDeLecture(base?)`, `Mise.lecture`, `Mise.formulaire` | La largeur de lecture (`.largeurDeLecture()` de l'iOS) : 720 dp (480 pour un formulaire de l'entrée), agrandie avec la taille du texte de l'appareil ; suivie de `fillMaxWidth()`, centrée par son parent. Entrée, connexion, FAQ, Profil, À propos, annuaire, fiche d'affaire, sondage, pages à onglets. Aucun `widthIn(max = …)` de lecture à la main (`verifier-depot.sh`, #69). |
| `MesuresDuSite.rayon` | **Générée** (`jetonsCharte`, `scripts/generer_mesures.py`) : les mesures du site en dp, que `MesuresTest` confronte à `Mise` — un écart non déclaré, caduc ou dont le jeton a bougé échoue (#2). |
| `Typo.titre()`, `Typo.libelle()` | Titre en serif (`Font.titre`), libellé de section (`.styleLibelle()`) — ce dernier par `Libelle` seul. |
| `Pictogrammes.icone(lucide)`, `Pictogrammes.parNom` | Une icône du site (nom Lucide) en icône de Material ; un nom absent prend le repli. Les tests refusent qu'une page, une rubrique du fil ou une nature d'affaire générées en manquent. ⚠️ L'iOS dessine les tracés Lucide du fil ; leur catalogue n'est pas publié avec la release. |
| `NaturesDuFil.parType`, `NatureDuFil.de(type)`, `NatureDuFil.inconnue` | **Générée** (`naturesDuFil`) : ce que le fil montre d'un type d'élément — `libelle`, `couleur` et `fond` (des JETONS de `Couleurs` : `nature.couleur(LocalCouleurs.current)`), `icone`. Un type inconnu : neutre. |
| `NaturesAffaire.toutes`, `NatureAffaire` | **Générée** (`naturesAffaire`, `teinteNature`) : les natures d'une affaire dans l'ordre du site — `code`, `libelle`, `icone`, `badge` (pour `PastilleTeinte`). |
| `Mouvement.sortie` | La courbe d'entrée (ease-out marquée) : passage d'un écran, apparition d'une rangée, fondu d'un aperçu. |
