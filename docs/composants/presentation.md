<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Composants communs — la présentation

Suite de [`docs/COMPOSANTS.md`](../COMPOSANTS.md) (règles, navigation, session, écran,
charte) : l'avis, les pages à onglets, la cloche, les formats, le texte du site, les pièces
jointes, la feuille pleine. Même contrat : un écran consomme cette API sans la modifier.

## Avis éphémère — `fr.coprofirst.app.commun`

La phrase brève qui suit un geste (le « toast » du site) : l'écran la DIT, seul
`AvisEphemere` la montre. Elle monte du bas (fondu seul quand les animations de l'appareil
sont coupées), reste `AvisDuSite.DUREE_MS` — **générée** depuis `dureeToastMs` de
`tables-clients.json` (`DUREE_TOAST_MS` du site, 4 s), comme l'iOS (`AvisDuSite`) —, puis
se retire. Elle est annoncée au lecteur d'écran (région vivante) et suivie d'un retour
haptique selon son ton. Une phrase dite remplace celle qui est à l'écran ; le retrait d'une
phrase n'efface jamais celle qui l'a remplacée.

| API | Pendant iOS | Usage |
|---|---|---|
| `AvisDuGeste()` | `AvisDuGeste` | L'avis d'un écran : `dire(texte, ton = TonAvis.Succes)`, `dire(PhraseAvis)` ; `texte`, `phrase` (lus par l'avis seul). |
| `avis.direApresFermeture(texte, ton)`, `avis.feuilleFermee()` | idem | Dite par une FEUILLE : la phrase attend que la feuille soit fermée (`feuilleFermee()` dans son `fermer`) — sinon elle passerait derrière. |
| `TonAvis` (`Succes`, `Avertissement`, `Erreur`, `Info`), `TonAvis.depuis(v)` | `TonAvis` | Le ton du site (`success`, `warning`, `error`, `info`) : le pictogramme, les couleurs et le retour haptique ; un ton servi inconnu se dit en `Info`. |
| `AvisEphemere(avis) { contenu }` | `.avisEphemere(avis)` | Le contenu, et l'avis en bas, par-dessus (repère `avis`). Le cadre à onglets le pose déjà : un onglet dit `contexte.avis.dire(…)`. |

Les couleurs suivent le ton, comme l'avis du site (`.toast-…` de `Toast.svelte`) : texte, fond et filet d'un
état de la charte, lisibles en clair et en sombre (#685 ; `TeintesDeLAvisTest` mesure 4,5 pour 1 au moins, sur
chaque palette). ⚠️ `teinteDuTon` de `tables-clients.json` est celle des verdicts du journal
(`journal-verdicts.ts`), pas celle de l'avis.

```kotlin
val avis = remember { AvisDuGeste() }
val ressources = LocalResources.current
AvisEphemere(avis, Modifier.fillMaxSize()) {
    // … un geste réussi :
    avis.dire(ressources.getString(R.string.monlot_acces_enregistre))
}
```

## Pages à onglets — `fr.coprofirst.app.commun.onglets`

Une page du site à onglets (Espace CS, Paramétrage…) déclare sa TABLE d'onglets ; le cadre
fait le reste, comme `CadreAOnglets` de l'iOS : barre d'onglets dans l'ordre du site,
filtrée par les droits du compte (`OngletsDuSite.ouverts(page, droits)`), descriptif de
l'onglet (généré), défilement, « tirer pour actualiser », avis éphémère, « page réservée »
si le compte n'en ouvre aucun. Le titre est celui de la barre du haut : le cadre n'en pose
pas. L'onglet rend son CONTENU — une `Column`, jamais une `LazyColumn` (le cadre défile).

| API | Pendant iOS | Usage |
|---|---|---|
| `CadreAOnglets(contexte, page)` | `CadreAOnglets` | Le cadre ; repères `onglet.<id>`, `onglets.reservee`. |
| `PageAOnglets(id, ecrans, reserve, renvoieAuSite = false, chemins = …)` | `PageAOnglets` | `ecrans` : id d'onglet du site → `@Composable (ContexteOnglet) -> Unit`, une ligne par onglet ; `reserve` : la phrase (`@StringRes`) de la page réservée. `renvoieAuSite` : la barre n'offre que les onglets inscrits, puis « Sur le site ». `descriptifs`, `routes` : ceux du site par défaut. `chemins` : sous un onglet laissé au site, un `CheminVersUnOnglet(texte, vise)`, le lien que le site y donne vers un onglet que l'app porte — par la porte, sinon sa page du site (repère `site.chemin.<id>`, #697). `ContexteOnglet.visiter(onglet, cible)` ouvre un autre onglet de la page sur ce qu'on lui demande de montrer (il le lit dans `ContexteOnglet.cible`) ; le « retour » du système ramène au premier, tel qu'on l'a laissé. |
| `ContexteOnglet` | `ContexteOnglet` | Ce qu'un onglet reçoit : `page`, `onglet`, `session`, `droits`, `avis` (`avis.dire(…)`), `actualisation` (augmente à chaque « tirer pour actualiser » : `Chargement(cle = contexte.actualisation)`), `barre` (`ActionsDeBarre(contexte.barre) { … }`), `ouvrir` (la porte du menu : `contexte.ouvrir(Destination.Element("affaire", id))`). |
| `BarreOnglets(onglets, actif, marges?) { choisir }` | `BarreOnglets` | La barre seule, pour une page qui garde sa mise en page (Mes lots & accès, Prestataires, Résidence) : `Pastille` qui défilent de côté, repères `onglet.<id>`. Une page que le site range en rubriques (Espace CS, Paramétrage, #809) les montre au-dessus, soulignées, et ne montre que les onglets de celle qui est ouverte. |
| `OngletBientot(onglet)` | `OngletBientot` | Un onglet du site que l'app ne porte pas encore : « Bientôt » (posé par le cadre). |
| `OngletSurLeSite(onglets, descriptifs, routes, adresse, chemins, ouvrir)` | `OngletSurLeSite` | Les onglets laissés au site, chacun avec son lien (repère `site.onglet.<id>`), ouvert par le navigateur à l'adresse de la résidence (posé par le cadre). |
| `OngletsSurLeSite.lien(route, adresse)` | `OngletSurLeSite.lien` | L'adresse d'un onglet sur le site, sous celle de la résidence (qui peut porter un chemin) ; `null` pour ce qui n'est pas un chemin. |
| `OngletsDeLaPage(page, portes, renvoieAuSite, droits, surLeSite)` | — | La logique de la barre (`barre`, `ailleurs`, `actif(choisi)`), testée sur la JVM. |

```kotlin
// fonctions/espacecs/EcranEspaceCS.kt — inscrit par InscriptionEspaceCS : "espace-cs" to { EcranEspaceCS(it) }
@Composable
fun EcranEspaceCS(contexte: ContexteDeMenu) = CadreAOnglets(
    contexte,
    PageAOnglets(
        "espace-cs",
        mapOf(
            "validations" to { onglet -> OngletComptesCS(onglet) }, // commun.validations

            "badges" to { onglet -> OngletBadges(onglet) },
        ),
        reserve = R.string.espacecs_reserve,
    ),
)

@Composable
fun OngletBadges(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceBadgesApi(contexte.session) }
    Chargement(charger = { service.parc() }, cle = contexte.actualisation, squelette = { … }) { parc, recharger ->
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) { … contexte.avis.dire(…) … }
    }
}
```

## Cloche — `fr.coprofirst.app.navigation`

| API | Pendant iOS | Usage |
|---|---|---|
| `BoutonCloche(page, nonLues) { ouvrir }` | `ClocheNotifications` | Dans la barre du haut de chaque page de la résidence (posée par `EcranResidence`, après les actions de l'écran ; repère `cloche`). Au-delà de zéro non lue, un point `danger` (repère `cloche.point`, `bell.badge` de l'iOS), et « 12 non lues » dit par TalkBack. |
| `CompteurNonLues.partage` : `nombre(residence)`, `noter(residence, n)`, `relire(residence) { lire }`, `demanderRelecture(residence)` et `relectures` (#280) ; `CompteurNonLues.phrase(n)` | `CompteurNonLues` | Le nombre de non lues de CHAQUE résidence (clé : `Installation.url`), lu par la cloche en composition. Aucune route ne le sert seul : il se compte sur GET /notifications — la page des notifications le note à chaque lecture et à chaque geste, la résidence le relit à son ouverture (`ParcoursResidence.relireNonLues`) ; un échec garde le nombre noté. `phrase` : « 1 non lue », « 12 non lues ». |
| `FeuilleNotifications(page, contexte, fermer)` | `.feuilleNotifications` | La page `notifications` DU REGISTRE (`RegistreDesMenus`), en feuille : son titre et le sous-titre que son écran déclare (`SousTitreDeBarre`), ses actions (`ActionsDeBarre` : la barre de la feuille), « OK » (repère `notifications.ok`). |
| `Cloche.page` | — | La page des notifications (`PagesParDefaut.horsMenu`, générée) ; absente : pas de cloche. |

Le nombre se relit à l'ouverture de la résidence, sur la page des notifications, et à
l'arrivée d'une notification push pour la résidence ouverte (`CompteurNonLues.demanderRelecture`,
écouté par l'écran de la résidence, #280).

## Formats — `fr.coprofirst.app.commun.formats.FormatsDuSite`

Les formats du site (`FormatsDuSite`), fr-FR, à l'heure de Paris ; « — » pour une
valeur absente. Dates : `date`, `dateCourte`, `dateLongue`, `dateHeure`,
`dateHeureCourte`, `heure`, `jourCourt`, `jourIso` (envoyé), `moisAnnee`, `moisCourt`,
`relatif` (« hier », « il y a 3 jours », comme `.relative(presentation: .named)` de l'iOS) —
chacune prend un `Instant` ou la chaîne ISO servie (`lire` : un jour seul à minuit UTC, un horodatage
par le transcodeur du client — sans fuseau, UTC, #552).
Nombres : `nombre`, `montant`, `octets`. Personnes : `nomServi(servi)` — le « Prénom NOM »
servi (`nom_affiche`, `locataire_nom_affiche`…), jamais composé dans un écran, sans repli ;
`nom(affiche, prenom, nom)`, son repli prénom-nom, est réservé à l'annuaire (une fiche pas
encore enregistrée n'a pas de nom servi) — `scripts/test_regles_servies.py` le refuse ailleurs (#356).

## Texte du site — `fr.coprofirst.app.commun.texte`

Le HTML riche du site (descriptions, textes du fil, suites, sondages — l'éditeur Tiptap)
ne s'affiche **jamais** tel quel, et ne se convertit nulle part ailleurs qu'ici : un
lecteur maison, sur la liste blanche du site, qui ne charge ni n'exécute rien. Une vue web
ou le lecteur HTML d'Android sont refusés par `verifier-depot.sh`.

| API | Pendant iOS | Usage |
|---|---|---|
| `TexteRiche(html, style?, couleur?)` | `TexteRiche` | Le texte riche d'un détail : gras, italique, souligné, barré, code, titres, citations, `br`, `hr`, listes à puces et numérotées avec **retrait suspendu**, liens en `primary` (ouverts par le système). `style` : `bodyLarge` par défaut ; `couleur` : `text`. |
| `TexteDuSite.apercu(html)` | `.apercu` | Le texte simple d'une carte : balises retirées, entités décodées, paragraphes en espaces (la vue tronque ensuite). |
| `TexteDuSite.riche(html)`, `.blocs(html)` | `.riche`, `.blocs` | Les mêmes en `AnnotatedString` (pour un `Text` seul) ou bloc par bloc (`BlocDuSite` : `niveau`, `marqueur`, `texte`, `ecart`). `blocs(html).isEmpty()` : rien à montrer. |
| `TexteDuSite.html(saisi = …)` | `.html(saisi:)` | Un texte SAISI dans l'app → le HTML de l'éditeur du site (`<p>`, `<br>`, `<` échappé). À envoyer tel quel. |
| `TexteDuSite.saisi(html)` | `.saisi(html:)` | Le texte à réécrire d'un HTML servi — `null` si le réenregistrer perdrait sa mise en forme : l'écran le montre sans champ, avec la ressource `TexteDuSite.MISE_EN_FORME_AU_SITE`. |
| `TexteDuSite.lienSur(href)` | `.lienSur` | L'adresse si elle est absolue, d'un schéma de `ConstantesDuServeur.schemasDeLien`, sans caractère de contrôle ; sinon `null` (texte inerte). |
| `BalisesDuSite` | `BalisesDuSite` | La liste blanche, **générée** (`scripts/generer_tables.py`) : `balises`, `attributs` (`balisesAdmises`, `attributsAdmis` de `tables-clients.json`). |
| `ConstantesDuServeur` | `ConstantesDuServeur` | Ce que l'API applique sans le dire dans le contrat, **généré** (`scripts/generer_constantes.py`) depuis `constantes-clients.json` : `schemasDeLien`, `LONGUEUR_MIN_MOT_DE_PASSE`, `NOTE_MIN`, `NOTE_MAX`, `NOTE_REMARQUE`, `NOTE_PUBLIABLE`, `defautsPreferences`. |
| `Recherche.contientTousLesMots(champs, recherche)` | `Recherche` | Le filtre d'une liste : tous les mots, dans n'importe quel ordre, sans accents ni casse, sur ce que la ligne affiche. |
| `Recherche.DELAI_DE_FRAPPE_MS`, `RECHERCHE_AFFAIRES_MINIMALE` (`fr.coprofirst.api`, généré) | — | Une recherche SERVIE : le temps de finir un mot (250 ms) avant d'interroger le serveur, une frappe neuve annulant la précédente ; et le seuil d'une recherche d'affaires, lu dans le contrat (`minLength` de `q`, #223). Affaires et choix de l'affaire d'un avis. |

Exemple :

```kotlin
Carte { Text(TexteDuSite.apercu(affaire.description), maxLines = 3, overflow = TextOverflow.Ellipsis) }
TexteRiche(affaire.description, style = MaterialTheme.typography.bodyMedium)
val texte = TexteDuSite.saisi(affaire.description) // null : montrer, ne pas proposer de champ
```

## Pièces jointes — `fr.coprofirst.app.commun.pieces`

Les photos et documents joints à un élément (affaire, suite, message, carte du fil,
annonce) se rangent, se nomment et s'ouvrent ici, et nulle part ailleurs. **Pas d'ajout
de pièce** dans l'app, comme l'iOS : l'écran dit qu'elles s'ajoutent depuis le site.

| API | Pendant iOS | Usage |
|---|---|---|
| `PiecesJointes(urls)` | `PiecesJointes(urls:)` | Toutes les URL servies ensemble (`photosUrls + fichiersUrls`) → `photos`, `documents` (l'extension décide), dans l'ordre servi, sans doublon ; `vide`, `nombre`, `enClair` (« 2 photos, 1 pièce jointe », pour le lecteur d'écran d'une carte). |
| `Fichiers.estImage`, `.nomAffiche`, `.typeAffiche`, `.nomSansExtension`, `.nomSur` | `Fichiers` | Les règles du site (`fichiers.ts`) : nom montré sans le préfixe de téléversement, type « PDF », « WORD »…, nom sûr pour le disque. |
| `FichiersDuSite` | `FichiersDuSite` | **Générée** (`scripts/generer_constantes.py`, #169) depuis la release : `motifImage` et `prefixeStockage` (`constantes-clients.json`), `familles` (`famillesAffichageFichiers` de `tables-clients.json`). |
| `PiecesJointesVue(pieces, session, format = Grand\|Compact)` | `PiecesJointesView` | Un élément OUVERT : intitulé « Pièces jointes · N » (`Grand`), mosaïque des photos, puis lignes des documents ; un toucher ouvre la pièce. `Compact` : sous une suite ou un message, sans intitulé. Rien sans pièce. |
| `VignettePieces(pieces, session)` | `VignettePieces` | Une carte FERMÉE : la première photo et « +N », ou un trombone et le nombre de documents. Décorative : la carte dit `pieces.enClair`. |
| `FichierProtege.lire(base, client, chemin)` | `fichierProtege` | Les octets d'un fichier servi derrière la session, sur son seul hôte, au plus 32 Mo ; dans un `ouverture.fichier(…)`, un PDF que le client généré type en JSON (« Ma fiche », les étiquettes des clés, #814). |
| `PhotoProtegee(chemin, session, remplir?)` | `PhotoProtegee` | Une photo de `/uploads/` (avatar, photo de fiche…) : lue par la session, décodée à la taille du cadre, gardée en mémoire seulement. |
| `PhotoAEnvoyer.preparer(contenu, photo, coteMax)` → `PhotoPrete` (`image`, `jpeg`) | — | Une photo choisie sur l'appareil, avant l'envoi (#798) : redressée, au plus `coteMax` de côté (`COTE_PROFIL`, 800 px ; `COTE_PIECE`, 1600 px), réécrite en JPEG sans aucune métadonnée ; `null` si elle ne se lit pas. |
| `rememberChoixDePhoto(sansSelecteur)` → `ChoixDePhoto` ; `rememberPriseDePhoto(indisponible) { prise }` → `PriseDePhoto?` ; `PhotosPrises.effacer(contexte, photo)` | — | Une photo de la galerie, par le sélecteur du système, ou de l'appareil photo (`null` : pas de caméra), le droit demandé au premier toucher ; la photo prise s'écrit dans le cache de l'app, jamais dans la galerie, et l'écran l'efface (#814). |
| `rememberDroitDeCamera { suite }` → `DroitDeCamera` (`accorde`, `refuse`, `demander`) ; `CameraRefusee(modifier)` | — | Le droit `CAMERA`, demandé par `demander` seulement. Refusé, l'écran montre `CameraRefusee` : l'autorisation à rendre (« Autorisations › Appareil photo ») et « Ouvrir les réglages » ; rendu là-bas, il le voit en revenant. L'appareil photo d'une fiche et le lecteur de QR code (#818). |
| `SessionOuverte.envoyerLaPhoto(jpeg) { base, client, fichier -> … }` | — | L'envoi d'une photo préparée, sous un nom neutre ; s'arrêter coupe la requête, et le fichier du passage s'efface toujours (#798, #814). |
| `PhotosEnMemoire.garder(session, chemin, cote, image)` | — | Une photo que l'app vient d'envoyer, montrée aussitôt sans la relire du réseau. |
| `MosaiquePhotos(chemins, session, hauteur, enCours, ouvrir)` | `MosaiquePhotos` | La mosaïque seule (1, 2, ou 1 grande + 2 petites et « +N »). |
| `LigneDocument(nom, enCours, taille?, ouvrir)` | `LigneDocument` | Un document : type, nom sans extension, taille (`FormatsDuSite.octets`) si connue. `nom` : le chemin servi ou `fichier_nom`. |
| `rememberOuverture(session)` → `Ouverture` ; `AvisOuverture(ouverture)` | `quickLookPreview`, `DocumentView` | Ouvrir en grand : `piece(chemin)` (une pièce jointe), `document(id, nom)` (un document, par le client généré) ou `fichier(sous, cle, nom, defaut) { base, client -> …Api(base, client).get…Tlcharger(id) }` (tout fichier servi par une route : un rapport, un export) — copie dans le cache de l'app, puis l'app de l'appareil qui sait la montrer ; `enCours`, `echec` (session expirée, aucune app pour ce type…), dit par `AvisOuverture`, ou par `AvisOuverture(ouverture, avis)` dans l'avis bref quand la carte est loin dans une longue liste (#818). |
| `SessionOuverte.fichierProtege(chemin)` | `fichierProtege` | LA porte des fichiers de `/uploads/` (hors contrat) : l'hôte de la session et lui seul, sans redirection, erreurs en `ErreurService`. Dispensée nommément par `verifier-depot.sh`. |
| `PiecesLocales.fichierServi(session, sous, cle, nom, defaut) { base, client -> … }` | `fichierServi` | Un fichier servi par une ROUTE (rapport…) que le client généré télécharge, rangé dans le cache sous un nom sûr. |
| `PiecesLocales.effacer(contexte)` | `Fichiers.effacerLesCopies` | Copies et photos en mémoire effacées : au lancement, à la déconnexion, à « Oublier toutes les résidences » (déjà branché). |

⚠️ Divergences déclarées : Android n'a pas d'aperçu intégré comme Coup d'œil — la pièce
s'ouvre dans l'app de l'appareil (`ACTION_VIEW`, droit de lecture sur CE fichier) ; une
photo touchée s'ouvre seule (l'iOS feuillette toutes celles de l'élément) ; sous Android 8,
une photo n'est pas redressée selon son orientation EXIF.

Exemple :

```kotlin
val pieces = remember(affaire) { PiecesJointes(affaire.photosUrls.orEmpty() + affaire.fichiersUrls) }
PiecesJointesVue(pieces, contexte.session)                                   // l'affaire ouverte
PiecesJointesVue(PiecesJointes(message.fichiersUrls), contexte.session, format = FormatPieces.Compact)
Carte(Modifier.semantics { pieces.enClair?.let { stateDescription = it } }, ouvrir = ouvrir) {
    Row { Text(titre, Modifier.weight(1f)); VignettePieces(pieces, contexte.session) }   // une carte fermée
}

val ouverture = rememberOuverture(contexte.session)                          // un document du fil
LigneDocument(document.fichierNom, ouverture.enCours == "document-${document.id}", taille = document.tailleOctets) {
    ouverture.document(document.id, document.fichierNom)
}
AvisOuverture(ouverture)
```

## Feuille pleine — `fr.coprofirst.app.commun`

| API | Pendant iOS | Usage |
|---|---|---|
| `FeuillePleine(titre, repereOk, fermer, actions?, sousTitre?) { contenu }` | feuille `.large` | Une feuille pleine hauteur qui porte un écran : titre et `sousTitre` (`EnTeteDeBarre`), `actions` (sa barre), « OK » (`repereOk`) ; le contenu défile seul. Les notifications de la cloche et la fiche d'un sondage. |
| `ErreurService.phrase(ressources)` | `.phrase` | La phrase d'une erreur hors composition (l'avis d'un geste échoué). |

## Aperçu d'un envoi, champ requis — `fr.coprofirst.app.commun`

| API | Pendant iOS | Usage |
|---|---|---|
| `FeuilleApercu(chargeur, envoi, sansEnvoi, repere, fermer, envoyer)` | — | Voir ce qui partira avant de confirmer (`ApercuDiffusion.svelte`, #812) : chaque courriel servi, ses destinataires, ce qui ne partira pas. Rien ne se confirme tant que l'aperçu n'est pas lu ; repères `ReperesApercu`. |
| `EnteteRequis(texte, vide)` | — | L'en-tête d'un choix requis : son nom et l'astérisque, en rouge tant que rien n'est choisi. |
