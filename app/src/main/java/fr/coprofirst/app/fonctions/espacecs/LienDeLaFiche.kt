// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.apercu.ServiceNoms
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Ce qu'une réponse d'AIDE peut retenir un enregistrement (coprofirst#4408) : le serveur rejuge le lien de toute façon. */
private const val AIDE_MAX_MS = 4_000L

/** La réponse, ou `null` : trop longue ou refusée, l'enregistrement part sans elle. */
private suspend fun <T : Any> aide(demander: suspend () -> T): T? = withTimeoutOrNull(AIDE_MAX_MS) {
    try {
        demander()
    } catch (_: ErreurService) {
        null
    }
}

/**
 * Le lien d'une fiche du conseil ou du syndic à un inscrit, de la frappe à l'enregistrement (`AnnuaireMembres.svelte`,
 * coprofirst#4386, #825). Une fiche liée devenue celle d'un autre garde le lien, donc la photo du premier, que tous les résidents
 * voient : le conseil le confirme, ou revient à la fiche — avant l'envoi, ou après lui si seul l'enregistrement l'a révélé.
 */
@Stable
internal class LienDeLaFiche(
    ouverture: RapprochementEnSaisie,
    private val rapprocher: suspend (QuestionRapprochement) -> Rapprochement,
    private val noms: ServiceNoms,
) {
    var saisie by mutableStateOf(ouverture)
        private set

    /** La fiche à confirmer, telle que la question la nomme ; `null` : aucune question. */
    var question by mutableStateOf<String?>(null)
        private set

    /** Enregistrée, et toujours liée à cet inscrit alors qu'on est revenu à la fiche : le dire, sinon la quitter vaudrait « Garder le lien ». */
    var resteLieA by mutableStateOf<String?>(null)
        private set

    /** La boîte se ferme (« Revenir à la fiche »), PUIS son verbe agit (« Garder le lien ») : la dernière réponse du toucher compte. */
    private val reponse = MutableStateFlow<Boolean?>(null)

    fun saisir(prenom: String, nom: String) {
        saisie = saisie.saisir(prenom, nom)
    }

    fun repondre(servi: Rapprochement) {
        saisie = saisie.repondre(servi)
    }

    fun delier() {
        saisie = saisie.delier()
        resteLieA = null
    }

    /** « Garder le lien », ou « Revenir à la fiche ». */
    fun trancher(garder: Boolean) {
        reponse.value = garder
    }

    /** Confirmer ce qui doit l'être, envoyer, et prendre le lien enregistré. Vrai : la feuille se ferme. */
    suspend fun envoyer(nomServi: String?, envoi: suspend (RapprochementEnSaisie) -> RapprochementEnSaisie): Boolean {
        resteLieA = null
        saisie.questionDuLien?.let { q -> aide { rapprocher(q) }?.let(::repondre) }
        if (!confirmer(nomServi)) return false
        saisie = envoi(saisie)
        if (confirmer(nomServi)) return true
        resteLieA = saisie.inscrit ?: FormatsDuSite.TIRET
        return false
    }

    private suspend fun confirmer(nomServi: String?): Boolean {
        if (!saisie.aConfirmer) return true
        val fiche = nomServi ?: aide { noms.nomAffiche(saisie.prenom, saisie.nom) }
        reponse.value = null
        question = Identite(prenom = saisie.prenom, nom = saisie.nom, nomServi = fiche).nomAffiche
        return try {
            reponse.filterNotNull().first().also { garder -> if (garder) saisie = saisie.garder() }
        } finally {
            question = null
        }
    }
}

/** La question d'une fiche liée à un autre inscrit, au-dessus de sa feuille. */
@Composable
internal fun ConfirmationDuLien(lien: LienDeLaFiche) {
    val fiche = lien.question ?: return
    ConfirmationDeGeste(
        stringResource(R.string.espacecs_annuaire_lien_titre),
        stringResource(R.string.espacecs_annuaire_lien_texte, fiche, lien.saisie.inscrit ?: FormatsDuSite.TIRET),
        stringResource(R.string.espacecs_annuaire_lien_garder), ReperesEspaceCS.FEUILLE_GARDER_LIEN,
        fermer = { lien.trancher(garder = false) }, danger = false, renoncer = R.string.espacecs_annuaire_lien_revenir,
    ) { lien.trancher(garder = true) }
}

/**
 * Ce que le serveur a rapproché de la saisie : l'inscrit lié et « Délier », ou qu'aucun ne l'est ; et le logement (conseil).
 * « Délier » attend la réponse d'un envoi : il manquerait à ce qui est parti.
 */
@Composable
internal fun LienEtLogement(lien: LienDeLaFiche, batiment: String?, enCours: Boolean) {
    val saisie = lien.saisie
    if (saisie.lien != null) {
        // Au très grand texte, « Délier » passe sous le lien.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            InscritLie(Modifier.testTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE), saisie.inscrit)
            TextButton(onClick = lien::delier, enabled = !enCours, modifier = Modifier.heightIn(min = Mise.cible).testTag(ReperesEspaceCS.FEUILLE_DELIER)) {
                Text(stringResource(R.string.espacecs_annuaire_delier))
            }
        }
        lien.resteLieA?.let {
            EncartAvertissement(Modifier.testTag(ReperesEspaceCS.FEUILLE_RESTE_LIEE).semantics { liveRegion = LiveRegionMode.Polite }) {
                Note(stringResource(R.string.espacecs_annuaire_reste_liee, it), couleur = LocalCouleurs.current.warningTexte)
            }
        }
    } else if (saisie.sansInscrit) {
        val texte = if (saisie.retire) R.string.espacecs_annuaire_delie else R.string.espacecs_annuaire_aucun_inscrit
        LigneDeFiche(Icons.Outlined.LinkOff, stringResource(texte), Modifier.testTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT))
    }
    batiment?.takeIf { it.isNotBlank() }?.let {
        LigneDeFiche(Icons.Outlined.Apartment, stringResource(R.string.annuaire_bat, it), Modifier.testTag(ReperesEspaceCS.FEUILLE_LOGEMENT))
    }
}
