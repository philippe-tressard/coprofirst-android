// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.largeurDeLecture
import fr.coprofirst.app.commun.Actualisable
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.AvisEphemere
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.onglets.BarreOnglets
import fr.coprofirst.app.commun.onglets.DescriptifsRelus
import fr.coprofirst.app.commun.onglets.EnteteDeListe
import fr.coprofirst.app.commun.texte.TexteDuSite
import fr.coprofirst.app.navigation.ActionsDeBarre
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletVise
import fr.coprofirst.app.session.SessionOuverte

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS. */
object ReperesMonLot {
    fun onglet(id: String) = "onglet.$id"
    fun lot(id: Int) = "acces.lot.$id"

    fun perdu(id: Int) = "acces.perdu.$id"
    const val PERDU_CONFIRMER = "acces.perdu.confirmer"
    const val GESTES = "acces.gestes"
    const val DEMANDER = "acces.geste.demander"
    const val DECLARER = "acces.geste.declarer"
    const val DECLARER_CODE = "acces.declarer.code"
    const val DEMANDE_LOT = "acces.demande.lot"
    const val ENREGISTRER = "acces.feuille.enregistrer"
    const val SOUS_ONGLET_LOCATION = "acces.location.sousOnglet"

    // La liste des baux (coprofirst#4364) : sa recherche, la section d'une personne (à son premier bail), le bloc d'un lot.
    const val RECHERCHE_DES_BAUX = "acces.location.recherche"
    fun personneDuBail(premierBail: Int) = "acces.location.personne.$premierBail"
    fun lotDuBail(bail: Int) = "acces.location.lot.$bail"

    // Les badges sous un bail, en Gestion locative et en Espace CS › Baux (#667).
    fun badgesDuBail(bail: Int) = "acces.location.badges.$bail"
    fun remettreBadge(bail: Int, cle: String) = "acces.location.remettre.$bail.$cle"
    fun rendreBadge(bail: Int, cle: String) = "acces.location.rendre.$bail.$cle"

    // « Accès » et « Auto » d'un bail, et la feuille de ses badges : au conseil (#664), au bailleur (#681).
    fun accesDuBail(bail: Int) = "acces.location.acces.$bail"
    fun accesAuto(bail: Int) = "acces.location.auto.$bail"
    fun badgeDuBail(cle: String) = "acces.bail.badge.$cle"
    fun lotSource(lot: Int) = "acces.bail.source.$lot"
    const val BAIL_TRANSFERER = "acces.bail.transferer"
    const val BAIL_RECUPERER = "acces.bail.recuperer"
    const val BAIL_TOUT_RECUPERER = "acces.bail.tout-recuperer"
    const val BAIL_TOUT_RECUPERER_CONFIRMER = "acces.bail.tout-recuperer.confirmer"
    const val BAIL_HISTORIQUE = "acces.bail.historique"

    // L'historique d'un bail et les baux supprimés, communs aux trois lecteurs ; les baux terminés du locataire (#676).
    fun historiqueDuBail(bail: Int) = "acces.location.historique.$bail"
    const val BAUX_SUPPRIMES = "acces.location.supprimes"
    const val ARCHIVES_DU_LOCATAIRE = "acces.location.archives"

    // Rendre un lot, retirer un locataire sans bail, commenter un bail (#716).
    fun rendre(lot: Int) = "acces.lot.rendre.$lot"
    fun retirer(lot: Int, locataire: Int) = "acces.lot.retirer.$lot.$locataire"
    fun commenter(bail: Int) = "acces.location.commenter.$bail"
    const val RETOUR_MOTIF = "acces.retour.motif"
    const val COMMENTAIRE = "acces.geste.commentaire"
    const val LOTS_RENDUS = "acces.location.rendus"
    fun confier(id: Int) = "acces.confier.$id"
    fun reprendre(id: Int) = "acces.reprendre.$id"
    fun note(id: Int) = "acces.note.$id"
    fun modifieLe(id: Int) = "acces.modifieLe.$id"
    fun chezLocataire(id: Int) = "acces.chezLocataire.$id"
    const val CONFIER_FONCTION = "acces.confier.fonction"
    const val CONFIER_NOM = "acces.confier.nom"
    const val REPRENDRE_CONFIRMER = "acces.reprendre.confirmer"

    // « Exporter en PDF », en tête de « Ma fiche » (#696).
    const val EXPORTER_MA_FICHE = "mafiche.exporter"
}

/** Les deux gestes d'accès, chacun dans sa feuille. */
enum class FeuilleAcces { Demander, Declarer }

/**
 * « Mes lots & accès » (page `mon-lot`, #18), comme l'iOS (`AccesView`) : cinq onglets —
 * Mes lots, Mes badges d'accès (Vigik), Télécommandes de parking, Gestion locative (à qui
 * la gère), Ma fiche (#696). Les deux gestes d'accès sont dans la barre du haut, sur les deux onglets d'accès.
 */
@Composable
fun EcranMonLot(contexte: ContexteDeMenu) {
    val service = remember(contexte.session) { ServiceMonLotApi(contexte.session) }
    EcranMonLot(service, contexte.session, contexte.barre, contexte.droits, contexte.ouvrir, contexte.ongletVise, contexte.relireDroits)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EcranMonLot(
    service: ServiceMonLot,
    session: SessionOuverte,
    barre: BarreDuHaut,
    droitsConnus: DroitsOnglet,
    /** La porte du menu : « Ma fiche » y ouvre ses dossiers. */
    ouvrirDestination: (Destination) -> Boolean,
    /** L'onglet que vise un lien ou une alerte (#770) ; `null` : « Mes lots ». */
    ongletVise: OngletVise? = null,
    relire: suspend () -> UserRead?,
) {
    var vise by rememberSaveable(ongletVise) { mutableStateOf(ongletVise ?: OngletVise(DroitsMonLot.ONGLET_LOTS)) }
    // Retoucher l'onglet ouvert ne le quitte pas : son sous-onglet reste.
    val choisir = { onglet: String -> if (onglet != vise.onglet) vise = OngletVise(onglet) }
    var relecture by rememberSaveable { mutableIntStateOf(0) }
    var versionAcces by rememberSaveable { mutableIntStateOf(0) }
    var feuille by rememberSaveable { mutableStateOf<FeuilleAcces?>(null) }
    // L'avis du geste (le « toast » du site) : une feuille le dit à sa fermeture.
    val avis = remember { AvisDuGeste() }
    val ressources = LocalResources.current
    val annoncerApresFeuille: (Int) -> Unit = { texte -> avis.direApresFermeture(ressources.getString(texte)) }
    val fermerFeuille = {
        feuille = null
        avis.feuilleFermee()
    }

    AvisEphemere(avis, Modifier.fillMaxSize()) {
        Actualisable(enCours = false, actualiser = { relecture++ }, modifier = Modifier.fillMaxSize()) {
            Chargement(
                charger = { DonneesMonLot.lire(service, droitsConnus, relire) },
                cle = relecture,
                squelette = { SqueletteMonLot() },
            ) { donnees, recharger ->
                // Un onglet masqué ne s'atteint pas (la redirection du site).
                val ouvert = vise.onglet.takeIf { id -> donnees.onglets.any { it.id == id } } ?: DroitsMonLot.ONGLET_LOTS
                if (ouvert == DroitsMonLot.ONGLET_FICHE) {
                    // Elle porte sa liste paresseuse, qui ne se pose pas dans une page qui défile déjà.
                    OngletMaFiche(service.maFiche, service.plan, session, ouvrirDestination, relecture) {
                        EnteteDeListe(donnees.onglets, ouvert, DescriptifsRelus.affiche(DroitsMonLot.PAGE, ouvert), choisir)
                    }
                    return@Chargement
                }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BarreOnglets(donnees.onglets, ouvert, marges = PaddingValues(horizontal = Mise.marge), choisir = choisir)
                    Column(
                        Modifier.largeurDeLecture().fillMaxWidth().padding(horizontal = Mise.marge, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(Mise.ecart),
                    ) {
                        Descriptif(ouvert)
                        Page(ouvert, vise, donnees, service, versionAcces, relecture, avis, barre, recharger) { feuille = it }
                    }
                }
                when (feuille) {
                    FeuilleAcces.Demander -> FeuilleDemander(donnees.lots, service, fermer = fermerFeuille) {
                        annoncerApresFeuille(R.string.monlot_demande_envoyee)
                    }
                    FeuilleAcces.Declarer -> FeuilleDeclarer(service, fermer = fermerFeuille) { importResolu ->
                        annoncerApresFeuille(if (importResolu) R.string.monlot_acces_enregistre_import else R.string.monlot_acces_enregistre)
                        versionAcces++
                    }
                    null -> Unit
                }
            }
        }
    }
}

/** Le descriptif de l'onglet, relu (#418) : ceux des deux onglets d'accès décrivent la page web, ils se taisent. */
@Composable
private fun Descriptif(onglet: String) {
    val texte = DescriptifsRelus.affiche(DroitsMonLot.PAGE, onglet) ?: return
    Text(TexteDuSite.apercu(texte), style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
}

@Composable
private fun Page(
    onglet: String,
    vise: OngletVise,
    donnees: DonneesMonLot,
    service: ServiceMonLot,
    versionAcces: Int,
    relecture: Int,
    avis: AvisDuGeste,
    barre: BarreDuHaut,
    recharger: () -> Unit,
    ouvrir: (FeuilleAcces) -> Unit,
) {
    val acces = onglet == DroitsMonLot.ONGLET_BADGES || onglet == DroitsMonLot.ONGLET_TELECOMMANDES
    val erreur = donnees.erreurLots
    when {
        acces -> {
            GestesAcces(barre, donnees.droits.peutDemander(donnees.lots), ouvrir)
            val type = if (onglet == DroitsMonLot.ONGLET_BADGES) TypeAcces.Vigik else TypeAcces.Telecommande
            OngletAcces(type, donnees, service, versionAcces, avis, recharger)
        }
        erreur != null -> LectureImpossible(R.string.monlot_erreur_lots, erreur)
        onglet == DroitsMonLot.ONGLET_LOCATION -> OngletLocation(donnees, service, avis, recharger, vise)
        else -> OngletLots(donnees, service, relecture, avis, recharger)
    }
}

/**
 * « + » dans la barre du haut, comme l'iOS (`menuGestes`) : les deux gestes, qui ne disent
 * pas la même chose — « Nouvel accès » DEMANDE au syndic ce qu'on n'a pas, « Déclarer »
 * SIGNALE ce qu'on détient déjà. Posé tant que l'onglet d'accès est affiché.
 */
@Composable
private fun GestesAcces(barre: BarreDuHaut, peutDemander: Boolean, ouvrir: (FeuilleAcces) -> Unit) {
    ActionsDeBarre(barre) {
        var deplie by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { deplie = true }, modifier = Modifier.testTag(ReperesMonLot.GESTES)) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.monlot_gestes))
            }
            DropdownMenu(expanded = deplie, onDismissRequest = { deplie = false }) {
                if (peutDemander) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.monlot_nouvel_acces)) },
                        leadingIcon = { Icon(Icons.Outlined.AddCircleOutline, contentDescription = null) },
                        onClick = { deplie = false; ouvrir(FeuilleAcces.Demander) },
                        modifier = Modifier.testTag(ReperesMonLot.DEMANDER),
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.monlot_declarer_un_acces)) },
                    leadingIcon = { Icon(Icons.Outlined.Verified, contentDescription = null) },
                    onClick = { deplie = false; ouvrir(FeuilleAcces.Declarer) },
                    modifier = Modifier.testTag(ReperesMonLot.DECLARER),
                )
            }
        }
    }
}

/** Le squelette : une fiche de lot grisée. */
@Composable
private fun SqueletteMonLot() {
    Column(Modifier.padding(Mise.marge)) {
        Carte {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.squelette_lot), style = MaterialTheme.typography.titleLarge)
                repeat(5) { LigneFiche(stringResource(R.string.squelette_libelle), stringResource(R.string.squelette_valeur)) }
            }
        }
    }
}
