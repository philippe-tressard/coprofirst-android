// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.NoteEnCarte
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.texte.TexteRiche
import fr.coprofirst.app.navigation.OngletVise

/**
 * L'onglet « Gestion locative » (`OngletGestionLocative.svelte`) : les baux du BAILLEUR, ceux de ses lots — le conseil
 * compris, qui tient ceux de la résidence en Espace CS › Baux (coprofirst#3918, #656) —, avec les badges de chacun
 * (coprofirst#3955, #667), qu'il remet à son locataire ou reprend comme le conseil (#681). Le reste — créer ou terminer un
 * bail, corriger un locataire, l'inventaire — se fait sur le site, et l'écran le dit.
 */
@Composable
fun OngletLocation(donnees: DonneesMonLot, service: ServiceMonLot, avis: AvisDuGeste, recharger: () -> Unit, vise: OngletVise? = null) {
    val confies = service.badgesDuBailleur
    val ressources = LocalResources.current
    val gestes = gestesDesBadges(confies, avis, recharger = recharger)
    var ouvert by remember { mutableStateOf<Bail?>(null) }
    // La liste se relit APRÈS la fermeture de la feuille, comme en Espace CS › Baux.
    var aRelire by remember { mutableStateOf(false) }
    val boutons: @Composable (Bail) -> Unit = { bail ->
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BoutonsDesBadges(bail, confies, gestes.affecter) { ouvert = it } }
    }
    if (donnees.erreurBaux != null) {
        LectureImpossible(R.string.monlot_erreur_baux, donnees.erreurBaux)
    } else {
        ListeDeBaux(donnees.baux, donnees.lots, service.historiqueDuBailleur, avis, boutons, vise = vise) { bail ->
            BadgesDuBail(bail, donnees.badges, gestes.surUnBadge.takeIf { confies.decide(bail) })
        }
    }
    NoteDeBaux(R.string.monlot_gestes_location_sur_le_site)
    ouvert?.let { bail ->
        val fermer = {
            ouvert = null
            avis.feuilleFermee()
            if (aRelire) recharger()
            aRelire = false
        }
        FeuilleAccesBail(bail, donnees.lots.firstOrNull { it.id == bail.lotId }?.type, confies, fermer) { texte, ton ->
            avis.direApresFermeture(ressources.getString(texte), ton)
            aRelire = true
        }
    }
}

/**
 * Les baux, actifs ou archives (les deux sous-onglets du site, `bauxParEtat`), une carte par personne et
 * l'inventaire de chaque bail : la liste commune à « Gestion locative » et à Espace CS › Baux (#656), comme
 * `OngletGestionLocative` du site, que ses deux écrans emploient. `gestes` pose sous un bail ceux de l'écran
 * qui en a, `badges` ceux de son lot, `accueil` sous l'en-tête de la personne ceux qui la visent, elle ; `lots` nomme le lot d'un
 * bail (ceux du compte, ou ceux de la résidence pour le conseil) ; `historique`, ce qui s'est fait sur chacun, et aux Archives
 * les baux supprimés (#676) et les lots rendus sans bail (#716) ; `avis` dit le commentaire ajouté à un bail.
 * `auConseil` : ce que les Archives rangent pour lui seul (#788).
 * `vise` : l'alerte d'un lot rendu ouvre la liste sur ses Archives, où le motif se lit (#770).
 */
@Composable
fun ListeDeBaux(
    baux: List<Bail>,
    lots: List<LotDuCompte>,
    historique: HistoriqueDesBaux,
    avis: AvisDuGeste,
    gestes: (@Composable (Bail) -> Unit)? = null,
    accueil: (@Composable (Bail) -> Unit)? = null,
    vise: OngletVise? = null,
    auConseil: @Composable () -> Unit = {},
    badges: @Composable (Bail) -> Unit = {},
) {
    var archives by rememberSaveable(vise) { mutableStateOf(vise?.sous == SOUS_ONGLET_ARCHIVES) }
    val actifs = baux.filter { it.enCours }
    val termines = baux.filter { it.termine }
    val groupes = GroupesDeBaux.parLocataire(if (archives) termines else actifs)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag(ReperesMonLot.SOUS_ONGLET_LOCATION)) {
        listOf(
            false to stringResource(R.string.monlot_baux_actifs, actifs.size),
            true to stringResource(R.string.monlot_archives, termines.size),
        ).forEachIndexed { rang, (valeur, libelle) ->
            SegmentedButton(
                selected = archives == valeur,
                onClick = { archives = valeur },
                shape = SegmentedButtonDefaults.itemShape(rang, 2),
            ) { Text(libelle) }
        }
    }
    if (groupes.isEmpty()) {
        NoteEnCarte(stringResource(if (archives) R.string.monlot_aucun_bail_termine else R.string.monlot_aucun_bail_actif_point))
    } else {
        val pose = SurChaqueBail(historique, avis, gestes, badges)
        groupes.forEach { groupe ->
            val premier = groupe.baux.first()
            CarteDeBaux(
                PersonneDuBail(premier.nomLocataire, premier.locataireEmail, premier.locataireTelephone),
                groupe.baux, { bail -> lots.firstOrNull { it.id == bail.lotId } }, pose,
            ) { accueil?.invoke(premier) }
        }
    }
    if (archives) {
        BauxSupprimes(historique, baux)
        LotsRendus(historique, baux)
        auConseil()
    }
}

/** Le sous-onglet « Archives » des baux, tel que le site le nomme (`OngletsDuSite.sousOnglets`). */
private const val SOUS_ONGLET_ARCHIVES = "archives"

/** La phrase qui suit la liste : où se font les gestes qu'elle n'offre pas. */
@Composable
fun NoteDeBaux(texte: Int) {
    Text(
        stringResource(texte),
        style = MaterialTheme.typography.bodySmall,
        color = LocalCouleurs.current.textMuted,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** L'autre partie du bail, en tête de sa carte : le locataire pour qui loue, le propriétaire pour le locataire (`role`). */
class PersonneDuBail(val nom: String, val courriel: String?, val telephone: String?, val role: Int? = null)

/** Ce qu'un écran pose sur chaque bail de la carte commune : son historique, ses gestes, les badges de son lot. */
class SurChaqueBail(
    val historique: HistoriqueDesBaux,
    /** Dit le commentaire ajouté, une fois sa feuille fermée (#716). */
    val avis: AvisDuGeste,
    val gestes: (@Composable (Bail) -> Unit)? = null,
    val badges: @Composable (Bail) -> Unit = {},
)

/**
 * Une personne et ses baux, la même carte pour le conseil, le bailleur et le locataire (`BlocBail.svelte`, coprofirst#3974) :
 * coordonnées, statut, puis chaque bail. Ils ne diffèrent que par ce que l'écran y `pose` ; chacun le commente (#716).
 */
@Composable
fun CarteDeBaux(personne: PersonneDuBail, baux: List<Bail>, lot: (Bail) -> LotDuCompte?, pose: SurChaqueBail, sousLaTete: @Composable () -> Unit = {}) {
    val couleurs = LocalCouleurs.current
    Carte {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TeteDeCarte(personne.nom) { PastilleTeinte(LibellesMonLot.statutBail(baux.first().statut)) }
            personne.role?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted) }
            Coordonnees(personne.courriel, listOfNotNull(personne.telephone))
            sousLaTete()
            baux.forEach { bail ->
                // Chaque section dépliée reste à son bail quand la liste change.
                key(bail.id) {
                    HorizontalDivider(color = couleurs.border)
                    UnBail(bail, lot(bail), plusieurs = baux.size > 1, pose)
                }
            }
        }
    }
}

@Composable
private fun UnBail(bail: Bail, lot: LotDuCompte?, plusieurs: Boolean, pose: SurChaqueBail) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (lot != null) {
                Text(lot.designation(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            }
            if (plusieurs) PastilleTeinte(LibellesMonLot.statutBail(bail.statut), compacte = true)
            if (bail.sansBailleur) PastilleTeinte(stringResource(R.string.monlot_sans_bailleur), "badge-gray", compacte = true)
        }
        LigneFiche(stringResource(R.string.monlot_entree_le), entreeLue(bail.dateEntree, bail.entreeConnue))
        LigneFiche(stringResource(R.string.monlot_sortie_prevue_le), FormatsDuSite.dateCourte(bail.dateSortiePrevue))
        val enregistree = bail.sortieEnregistree
        if (enregistree != null) {
            LigneFiche(
                stringResource(R.string.monlot_sortie_enregistree_le),
                stringResource(R.string.monlot_jour_inclus, FormatsDuSite.dateCourte(enregistree.toString())),
            )
        } else if (bail.dateSortieReelle != null) {
            LigneFiche(stringResource(R.string.monlot_sortie_reelle_le), FormatsDuSite.dateCourte(bail.dateSortieReelle))
        }
        bail.notes?.takeIf { it.isNotEmpty() }?.let { TexteRiche(it, style = MaterialTheme.typography.bodyMedium) }
        pose.badges(bail)
        Inventaire(bail.objets)
        var revision by remember { mutableIntStateOf(0) }
        HistoriqueDuBail(bail.id, pose.historique, revision)
        CommenterLeBail(bail.id, pose.historique, pose.avis) { revision++ }
        pose.gestes?.invoke(bail)
    }
}

/** L'inventaire d'un bail (`InventaireBail.svelte`), en lecture, replié d'abord. */
@Composable
private fun Inventaire(objets: List<ObjetRemis>) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    val couleurs = LocalCouleurs.current
    val titre = pluralStringResource(R.plurals.monlot_inventaire, objets.size, objets.size)
    Column {
        EnTeteDepliable(ouvert, titre, { ouvert = !ouvert }, teinte = couleurs.primary) {
            Text(titre, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = couleurs.primary, modifier = Modifier.weight(1f))
        }
        AnimatedVisibility(ouvert) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (objets.isEmpty()) {
                    Text(stringResource(R.string.monlot_aucun_objet), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
                }
                objets.forEach { LigneObjet(it) }
            }
        }
    }
}

@Composable
private fun LigneObjet(objet: ObjetRemis) {
    val couleurs = LocalCouleurs.current
    val details = buildList {
        add(stringResource(R.string.monlot_objet_quantite, FormatsDuSite.nombre(objet.quantite)))
        objet.reference?.takeIf { it.isNotEmpty() }?.let { add(it) }
        add(stringResource(R.string.monlot_objet_remis, FormatsDuSite.date(objet.remisLe)))
        if (objet.renduLe != null) add(stringResource(R.string.monlot_objet_rendu, FormatsDuSite.date(objet.renduLe)))
    }
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text(LibellesMonLot.typeObjet(objet.type), style = MaterialTheme.typography.bodyMedium)
            Text(objet.libelle, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = couleurs.text)
            PastilleTeinte(LibellesMonLot.statutObjet(objet.statut), compacte = true)
        }
        Text(details.joinToString(Separateur.point), style = MaterialTheme.typography.bodySmall, color = couleurs.textMuted)
    }
}
