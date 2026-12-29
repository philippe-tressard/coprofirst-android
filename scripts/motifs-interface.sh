#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# Les motifs interdits des composants communs de l'interface — lu par verifier-depot.sh (`.`), qui fournit `interdire`, `autotest_motif`,
# `echec` et `FICHIERS` ; il ne se lance pas seul (#535).
[ "${BASH_SOURCE[0]}" != "$0" ] || { echo "❓ INCONNU : motifs-interface.sh se lit par scripts/verifier-depot.sh"; exit 2; }

# Le bouton plein (texte `surPlein` sur un fond plein de la charte, comme le `.plein` de
# l'iOS) s'écrit une fois, dans `Boutons.kt` (`BoutonPlein`, `BoutonPleinDestructif`) : un
# `Button(` de Material ailleurs reprendrait les couleurs par défaut, illisibles au sombre
# (constaté le 15/11/2026).
BOUTON_PLEIN='(^|[^A-Za-z])Button\('
autotest_motif "bouton plein" "$BOUTON_PLEIN" '    Button(onClick = f) { Text("x") }' '    TextButton(onClick = f) { Text("x") }'
interdire "$BOUTON_PLEIN" "bouton plein écrit à la main — passer par BoutonPlein ou BoutonPleinDestructif" '^app/src/main/java/fr/coprofirst/app/commun/Boutons\.kt$'

# La machine d'envoi d'un geste (drapeau levé, appel, erreur gardée, drapeau rendu) s'écrit
# une fois, `Envoi` (commun/Envoi.kt, #324) : recopiée dans vingt sites, elle divergeait déjà
# (fermeture avant ou après le drapeau, double envoi gardé ou non). Deux lectures en sont
# dispensées, nommément : elles ne sont pas des envois (une relecture que la suivante remplace,
# une recherche à la frappe dont l'échec se tait).
ENVOI_MAIN='^[[:space:]]*(envoi|enCours)[A-Za-z]* = true[[:space:]]*$|var (envoi|enCours)[A-Za-z]* by (remember \{ )?mutableStateOf\(false\)'
autotest_motif "envoi recopié" "$ENVOI_MAIN" '                envoi = true' '    val envoi = rememberEnvoi()'
autotest_motif "drapeau d'envoi recopié" "$ENVOI_MAIN" '    var enCours by remember { mutableStateOf(false) }' '            enCours = true,'
interdire "$ENVOI_MAIN" "machine d'envoi recopiée — passer par Envoi (commun/Envoi.kt)" \
  '^app/src/main/java/fr/coprofirst/app/(commun/Envoi|fonctions/admin/OngletTelemetrie|fonctions/prestataires/ChoixAffaireAvis)\.kt$'
# Le geste tenu PAR ÉLÉMENT (`enCours` = l'identifiant de la carte, #378) s'écrit une fois aussi :
# `GestesParElement` (commun/Envoi.kt). Quatre files le recopiaient, clé posée puis rendue au
# `finally`. Ouverture (commun/pieces/Ouverture.kt) en est dispensée nommément : c'est une
# ouverture de document, une seule à la fois, qui garde son échec par document — une autre machine.
GESTE_CLE_MAIN='var (envoi|enCours)[A-Za-z]* by (remember \{ )?mutableStateOf<[A-Za-z]+\?>\(null\)'
autotest_motif "geste par élément recopié" "$GESTE_CLE_MAIN" '    var enCours by mutableStateOf<Int?>(null)' '    class EtatFile : GestesParElement<Int> by gestesParElement()'
autotest_motif "geste par élément recopié dans un écran" "$GESTE_CLE_MAIN" '    var enCours by remember { mutableStateOf<Int?>(null) }' '    val gestes = remember { gestesParElement<Int>() }'
interdire "$GESTE_CLE_MAIN" "geste par élément recopié — passer par GestesParElement (commun/Envoi.kt)" \
  '^app/src/main/java/fr/coprofirst/app/commun/(Envoi|pieces/Ouverture)\.kt$'

# Une feuille qui envoie ne se ferme pas pendant son envoi (#504) : fermée, elle emportait sa
# portée et l'envoi avec, sans rien dire. Son état s'écrit une fois, `rememberEtatDeFeuille`
# (commun/Envoi.kt). Les feuilles sans envoi en sont dispensées, nommément : une feuille qui se
# met à envoyer quitte cette liste.
ETAT_FEUILLE_MAIN='rememberModalBottomSheetState\('
autotest_motif "état de feuille écrit à la main" "$ETAT_FEUILLE_MAIN" '    val etat = rememberModalBottomSheetState(skipPartiallyExpanded = true)' '    val etat = rememberEtatDeFeuille(envoi.enCours)'
SANS_ENVOI='entree/(FeuilleConfirmationHote|FeuilleGardeSession)|fonctions/(fil/FeuilleResume|residence/FeuilleResidence)'
interdire "$ETAT_FEUILLE_MAIN" "état de feuille écrit à la main — passer par rememberEtatDeFeuille (commun/Envoi.kt, #504)" \
  "^app/src/main/java/fr/coprofirst/app/(commun/Envoi|$SANS_ENVOI)\\.kt$"
# Et son enveloppe s'écrit une fois, `FeuilleDeSaisie` (#530) : fond, encarts, marges, titre, erreur.
autotest_motif "feuille écrite à la main" 'ModalBottomSheet\(' '    ModalBottomSheet(onDismissRequest = f, sheetState = e) {' '    FeuilleDeSaisie(envoi, etat, titre, fermer) {'
interdire 'ModalBottomSheet\(' "feuille écrite à la main — passer par FeuilleDeSaisie (commun/FeuilleDeSaisie.kt)" \
  "^app/src/main/java/fr/coprofirst/app/(commun/(FeuilleDeSaisie|FeuillePleine)|$SANS_ENVOI)\\.kt$"

# La confirmation d'un geste s'écrit une fois, `ConfirmationDeGeste` (#531) : un seul « Annuler », le verbe
# grisé hors ligne. Dispensées : les boîtes de saisie, l'abandon d'un brouillon, une proposition, un avis sans geste.
BOITES_A_PART='commun/(ConfirmationDeGeste|SignalementAuConseil|validations/GestesValidations)'
BOITES_A_PART+='|fonctions/(admin/(OngletATraiter|QuestionDeRole)|affaires/(FeuilleNouvelleAffaire|GestesHistorique)|profil/(ElementsProfil|FormulairesProfil))'
autotest_motif "confirmation écrite à la main" 'AlertDialog\(' '    AlertDialog(onDismissRequest = f,' \
  '    ConfirmationDeGeste(titre, null, verbe, repere, fermer) { agir() }'
interdire 'AlertDialog\(' "confirmation écrite à la main — passer par ConfirmationDeGeste (commun/ConfirmationDeGeste.kt)" \
  "^app/src/main/java/fr/coprofirst/app/($BOITES_A_PART)\\.kt$"

# Tirer pour actualiser s'écrit une fois, `Actualisable` (commun/Actualisable.kt), qui offre
# aussi Ctrl+R au clavier d'une tablette (⌘R de l'iOS, #69) : un `PullToRefreshBox` nu en
# priverait son écran — le `.refreshable` nu que refuse l'iOS.
TIRER_NU='PullToRefreshBox\('
autotest_motif "tirer pour actualiser nu" "$TIRER_NU" '    PullToRefreshBox(isRefreshing = false, onRefresh = f) {' '    Actualisable(enCours = false, actualiser = f) {'
interdire "$TIRER_NU" "PullToRefreshBox nu — passer par Actualisable (Ctrl+R)" '^app/src/main/java/fr/coprofirst/app/commun/Actualisable\.kt$'
# La largeur de lecture (`Mise.lecture`, `Mise.formulaire`) se pose par `largeurDeLecture()`,
# qui suit la taille du texte (#69) : treize `widthIn(max = …)` recopiés divergeaient
# déjà (480, 640, 720). Une petite borne de composant (moins de 400 dp) n'est pas une lecture.
LECTURE_MAIN='widthIn\(max = ([4-9][0-9]{2}|[0-9]{4,})\.dp'
autotest_motif "largeur de lecture à la main" "$LECTURE_MAIN" '    Column(Modifier.widthIn(max = 720.dp)) {' '    Text(t, Modifier.widthIn(max = 120.dp))'
interdire "$LECTURE_MAIN" "largeur de lecture écrite à la main — passer par largeurDeLecture() (charte/Mise.kt)"

# Le libellé en capitales (`.styleLibelle()` de l'iOS) s'écrit une fois, `Libelle` de
# commun/Fiche.kt : recopié à la main dans une vingtaine d'écrans, il divergeait déjà —
# ici sans capitales, là marqué titre, ailleurs en `titleSmall` (#84).
LIBELLE_MAIN='Typo\.libelle\('
autotest_motif "libellé à la main" "$LIBELLE_MAIN" '    Text(t.uppercase(), style = Typo.libelle())' '    Libelle(t, Modifier.semantics { heading() })'
interdire "$LIBELLE_MAIN" "libellé en capitales écrit à la main — passer par Libelle (commun/Fiche.kt)" '^app/src/main/java/fr/coprofirst/app/commun/Fiche\.kt$'
# Le titre de section aussi (#323) : deux niveaux, ceux de l'iOS — `Intertitre` (serif) et
# `TitreDeBloc` (titleMedium) —, réécrits cinq fois sous d'autres noms et déjà en deux styles.
TITRE_MAIN='fun (Intertitre|TitreDeBloc|Titre(De)?(Section|File))[[:space:]]*\(|titleMedium.*heading\(\)'
autotest_motif "titre de section à la main" "$TITRE_MAIN" 'private fun TitreSection(texte: Int) {' '    Intertitre(stringResource(t), ecartAuDessus = 0.dp)'
autotest_motif "titre de bloc à la main" "$TITRE_MAIN" '    Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })' '    TitreDeBloc(t, intro = i)'
interdire "$TITRE_MAIN" "titre de section écrit à la main — passer par Intertitre ou TitreDeBloc (commun/Fiche.kt)" '^app/src/main/java/fr/coprofirst/app/commun/Fiche\.kt$'

# Une feuille s'ouvre ENTIÈRE (`rememberModalBottomSheetState(skipPartiallyExpanded = true)`,
# passé en `sheetState`) : à mi-hauteur, son bouton de pied restait sous le bord sur un petit
# écran (« Me connecter à cette adresse », #119). Le défaut de Material est la mi-hauteur.
feuille_mi_hauteur() {  # $1 : un fichier ; écrit les lignes fautives
  grep -nE 'ModalBottomSheet\(' "$1" | grep -v 'sheetState' || true
  grep -nE 'rememberModalBottomSheetState\(\)' "$1" || true
}
d=$(mktemp -d)
printf '    ModalBottomSheet(onDismissRequest = fermer) {\n' > "$d/sans.kt"
printf '    val etat = rememberModalBottomSheetState()\n' > "$d/defaut.kt"
printf '    val etat = rememberModalBottomSheetState(skipPartiallyExpanded = true)\n    ModalBottomSheet(onDismissRequest = fermer, sheetState = etat) {\n' > "$d/sain.kt"
{ [ -n "$(feuille_mi_hauteur "$d/sans.kt")" ] && [ -n "$(feuille_mi_hauteur "$d/defaut.kt")" ] && [ -z "$(feuille_mi_hauteur "$d/sain.kt")" ]; } \
  || echec "verifier-depot.sh : autotest « feuille à mi-hauteur » en échec"
rm -rf "${d:?}"
while IFS= read -r f; do
  [ -f "$f" ] || continue
  fautes=$(feuille_mi_hauteur "$f")
  [ -z "$fautes" ] || echec "$f : feuille ouverte à mi-hauteur — sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true) ($fautes)"
done < <(grep -E "^($MODULES_CODE)/src/main/.*\\.kt$" <<< "$FICHIERS")

# Une préférence de l'appareil s'ouvre par `ReglagesPreferences` (#541) ; dispensés : les coffres qui
# chiffrent, et la langue, lue dans le module partagé avant que l'activité naisse.
PREFERENCES_MAIN='getSharedPreferences\('
autotest_motif "préférences ouvertes à la main" "$PREFERENCES_MAIN" 'val p = c.getSharedPreferences("x", 0)' 'val p = ReglagesPreferences(c, "x")'
interdire "$PREFERENCES_MAIN" "préférences ouvertes à la main — passer par ReglagesPreferences (commun/ReglagesAppareil.kt)" \
  '/(ReglagesAppareil|CoffreDuCompte|SessionsGardeesKeystore|CoffreLiaison|LangueAppliquee)\.kt$'
# Une relecture tirée du haut d'une liste s'écrit une fois, `relireEnVue` (commun/RelectureTiree.kt, #541).
autotest_motif "relecture tirée recopiée" 'rafraichissement = true' '_etat.update { it.copy(rafraichissement = true) }' 'relireEnVue(_etat, { copy(rafraichissement = it) }, ::relire)'
interdire 'rafraichissement = true' "relecture tirée recopiée — passer par relireEnVue (commun/RelectureTiree.kt)"

# Les dates et les nombres s'écrivent par `FormatsDuSite`, seul, à la règle du site
# (fr-FR, Paris) : aucun écran ne compose son propre format.
FORMAT_MAIN='DateTimeFormatter|SimpleDateFormat|NumberFormat|DecimalFormat|String\.format\(|"%[0-9.]*[df]"'
autotest_motif "formats" "$FORMAT_MAIN" 'val t = DateTimeFormatter.ofPattern("dd/MM")' 'val t = FormatsDuSite.dateCourte(instant)'
interdire "$FORMAT_MAIN" "format de date ou de nombre écrit à la main — passer par FormatsDuSite" '^partage/src/main/kotlin/fr/coprofirst/app/commun/formats/FormatsDuSite\.kt$'

# Le texte riche du site passe par SA porte, `commun/texte` (`TexteDuSite`, `TexteRiche`) :
# un lecteur maison sur la liste blanche générée, qui ne charge ni n'exécute rien. Une vue
# web ou le lecteur HTML d'Android chargeraient des ressources distantes — l'iOS refuse de
# même WKWebView et l'import HTML de NSAttributedString. Aucune dispense.
HTML_MAIN='WebView|Html\.fromHtml|HtmlCompat|loadData\('
autotest_motif "HTML hors de TexteDuSite" "$HTML_MAIN" '    Text(HtmlCompat.fromHtml(html, 0).toString())' '    TexteRiche(html = affaire.description)'
autotest_motif "vue web" "$HTML_MAIN" '    AndroidView(factory = { WebView(it) })' '    Text(TexteDuSite.apercu(html))'
interdire "$HTML_MAIN" "texte HTML rendu hors de commun/texte (vue web, lecteur HTML d'Android) — passer par TexteDuSite ou TexteRiche"

# Une rangée qui défile de côté s'écrit une fois, `RangeeDefilante` (#787) : recopiée treize fois, elle cachait ses dernières
# pastilles sans le dire, et la retenue pouvait rester hors de l'écran.
autotest_motif "rangée défilante écrite à la main" 'horizontalScroll\(' '    Row(Modifier.horizontalScroll(rememberScrollState())) {' '    RangeeDefilante {'
interdire 'horizontalScroll\(' "rangée qui défile écrite à la main — passer par RangeeDefilante (commun/RangeeDefilante.kt)" \
  '^app/src/main/java/fr/coprofirst/app/commun/RangeeDefilante\.kt$'
