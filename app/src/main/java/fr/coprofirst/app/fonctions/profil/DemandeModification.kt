// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.api.modeles.BatimentPublic
import fr.coprofirst.api.modeles.DemandeModifRead
import fr.coprofirst.api.modeles.StatutDemandeProfil
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * « Demander une modification (profil / bâtiment) », comme l'iOS
 * (`DemandeModificationView`) : la demande en attente, sinon le formulaire ; l'historique
 * en dessous. Le conseil syndical valide.
 */
@Composable
fun FeuilleDemandeModification(service: ServiceProfil, fermer: () -> Unit) {
    var demandes by remember { mutableStateOf<List<DemandeModifRead>>(emptyList()) }
    var batiments by remember { mutableStateOf<List<BatimentPublic>>(emptyList()) }
    var charge by remember { mutableStateOf(false) }
    var lecture by remember { mutableIntStateOf(0) }
    LaunchedEffect(lecture) {
        // Comme l'iOS : une lecture qui échoue laisse la liste vide, le formulaire reste ouvert.
        coroutineScope {
            val lues = async { ouVide { service.demandesModification() } }
            val lus = async { ouVide { service.batiments() } }
            demandes = lues.await()
            batiments = lus.await()
        }
        charge = true
    }
    FeuilleProfil(titre = stringResource(R.string.profil_titre_demande_modification), fermer = fermer) {
        val ouverte = demandeOuverte(demandes)
        when {
            // Un état que l'app ne connaît pas (#424) se dit sur la demande, comme l'iOS (#446).
            ouverte != null -> Section(
                if (ouverte.statutDemande == StatutDemandeProfil.EN_ATTENTE) stringResource(R.string.profil_demande_en_attente) else ReplisServis.ETAT,
                enRetrait = false,
            ) { TexteCourant(resume(ouverte)) }
            charge -> FormulaireDemande(service, batiments) { lecture++ }
        }
        if (demandes.isNotEmpty()) Historique(demandes)
    }
}

@Composable
private fun FormulaireDemande(service: ServiceProfil, batiments: List<BatimentPublic>, envoyee: () -> Unit) {
    var statut by remember { mutableStateOf<String?>(null) }
    var batiment by remember { mutableStateOf<Int?>(null) }
    var motif by remember { mutableStateOf("") }
    val envoi = rememberEnvoi()
    var reussi by remember { mutableStateOf(false) }
    val couleurs = LocalCouleurs.current
    Column(verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
        Choix(
            libelle = stringResource(R.string.profil_nouveau_profil),
            choix = listOf(null to stringResource(R.string.profil_inchange)) + Roles.demandables.map { (v, l) -> v to l.libelle },
            choisi = statut,
            repere = ReperesProfil.DEMANDE_STATUT,
        ) { statut = it }
        Choix(
            libelle = stringResource(R.string.profil_batiment_souhaite),
            choix = listOf(null to stringResource(R.string.profil_inchange_tirets)) +
                batiments.map { it.id to stringResource(R.string.profil_batiment_numero, it.numero) },
            choisi = batiment,
            repere = ReperesProfil.DEMANDE_BATIMENT,
        ) { batiment = it }
        ChampProfil(motif, stringResource(R.string.profil_motif), ReperesProfil.DEMANDE_MOTIF, exemple = stringResource(R.string.profil_motif_exemple), lignes = 3) {
            motif = it
        }
        Note(stringResource(R.string.profil_validation_cs))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Mise.proche)) {
        val geste = gesteEnLigne(statut != null || batiment != null)
        BoutonPlein(
            R.string.profil_envoyer_demande,
            geste.modifier.testTag(ReperesProfil.DEMANDE_ENVOYER),
            actif = geste.actif,
            enCours = envoi.enCours,
        ) {
            envoi.lancer(echec = { reussi = false }) {
                service.demanderModification(statut, batiment, motif)
                reussi = true
                envoyee()
            }
        }
        if (reussi) Note(stringResource(R.string.profil_demande_envoyee_cs), couleur = couleurs.successTexte)
        envoi.erreur?.let { Note(it.phrase(), couleur = couleurs.danger) }
    }
}

@Composable
private fun Historique(demandes: List<DemandeModifRead>) {
    val couleurs = LocalCouleurs.current
    Section(stringResource(R.string.profil_historique, demandes.size), enRetrait = false) {
        demandes.forEachIndexed { i, demande ->
            if (i > 0) HorizontalDivider(Modifier.padding(vertical = Mise.proche), color = couleurs.border)
            Column(verticalArrangement = Arrangement.spacedBy(Mise.serre)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Note(FormatsDuSite.dateCourte(demande.creeLe.toInstant()))
                    Note(demande.statutDemande.libelle(), fort = true)
                }
                TexteCourant(resume(demande))
                demande.motifRefus?.let { Note(it, couleur = couleurs.danger) }
            }
        }
    }
}

/**
 * La demande qui tient le formulaire fermé : celle en attente, sinon une demande d'un état que
 * l'app ne connaît pas — seule une demande approuvée ou rejetée le rouvre (#446).
 */
internal fun demandeOuverte(demandes: List<DemandeModifRead>): DemandeModifRead? =
    demandes.firstOrNull { it.statutDemande == StatutDemandeProfil.EN_ATTENTE }
        ?: demandes.firstOrNull { it.statutDemande !in DEMANDES_CLOSES }

/** Les états d'une demande close : seuls ils rouvrent le formulaire. */
private val DEMANDES_CLOSES = setOf(StatutDemandeProfil.APPROUVEE, StatutDemandeProfil.REJETEE)

/** Une lecture, ou rien si elle échoue. */
private suspend fun <T> ouVide(lire: suspend () -> List<T>): List<T> = try {
    lire()
} catch (_: ErreurService) {
    emptyList()
}

@Composable
private fun StatutDemandeProfil.libelle(): String = when (this) {
    StatutDemandeProfil.EN_ATTENTE -> stringResource(R.string.profil_etat_en_attente)
    StatutDemandeProfil.APPROUVEE -> stringResource(R.string.profil_etat_approuvee)
    StatutDemandeProfil.REJETEE -> stringResource(R.string.profil_etat_rejetee)
    // Un état qu'une installation plus récente sert, que l'app ne connaît pas encore (#424, #430).
    StatutDemandeProfil.UNKNOWN_DEFAULT_OPEN_API -> ReplisServis.ETAT
}

/** « Changement de type vers « Locataire » + déménagement vers Bât. B », comme le site. */
@Composable
private fun resume(demande: DemandeModifRead): String {
    val parties = listOfNotNull(
        demande.statutSouhaite?.let { stringResource(R.string.profil_resume_statut, Roles.statut(it).libelle) },
        demande.batimentNomSouhaite?.let { stringResource(R.string.profil_resume_batiment, it) },
    )
    return parties.joinToString(" + ").replaceFirstChar { it.uppercase() }
}

/** Un choix dans une liste déroulante (le `Picker` de l'iOS). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Choix(libelle: String, choix: List<Pair<T, String>>, choisi: T, repere: String, choisir: (T) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = ouvert,
        onExpandedChange = { ouvert = it },
    ) {
        OutlinedTextField(
            value = choix.firstOrNull { it.first == choisi }?.second.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(libelle) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ouvert) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).testTag(repere),
        )
        ExposedDropdownMenu(expanded = ouvert, onDismissRequest = { ouvert = false }) {
            choix.forEach { (valeur, texte) ->
                DropdownMenuItem(text = { Text(texte) }, onClick = {
                    choisir(valeur)
                    ouvert = false
                })
            }
        }
    }
}
