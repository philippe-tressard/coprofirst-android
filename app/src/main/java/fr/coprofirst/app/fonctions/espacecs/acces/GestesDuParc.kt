// SPDX-FileCopyrightText: 2027 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.acces

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.Envoi
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.fonctions.espacecs.AccesDuParc
import fr.coprofirst.app.fonctions.espacecs.lu

/** Les repères de la correction d'un accès (#821). */
object ReperesDuParc {
    fun corriger(acces: String) = "cs.badge.$acces.corriger"
    fun supprimer(acces: String) = "cs.badge.$acces.supprimer"
    const val SUPPRIMER_CONFIRMER = "cs.acces.supprimer.confirmer"
    const val CODE = "cs.acces.code"
    fun etat(code: String) = "cs.acces.etat.$code"
    const val PORTES = "cs.acces.portes"
    fun porte(code: String) = "cs.acces.porte.$code"
    const val REPRENDRE = "cs.acces.reprendre"
    const val EXCEPTION = "cs.acces.exception"
    const val TEXTES = "cs.acces.textes"
    const val NOTE = "cs.acces.note"
    const val COMMENTAIRE = "cs.acces.commentaire"
    const val DOSSIERS = "cs.acces.dossiers"
    const val DOSSIER = "cs.acces.dossier"
    fun detenteur(nom: String) = "cs.acces.detenteur.$nom"
    const val PRESTATAIRE = "cs.acces.prestataire"
    const val LOT = "cs.acces.lot"
    const val EN_MAIN = "cs.acces.en-main"
    const val RECHERCHE = "cs.acces.recherche"
    fun choix(id: Int) = "cs.acces.choix.$id"
    const val ENREGISTRER = "cs.acces.enregistrer"
    const val ABANDONNER = "cs.acces.abandonner"
}

/** Ce que le conseil corrige dans le parc, et ce que l'administrateur y supprime (`BadgesCopropriete.svelte`) : un accès à la fois. */
@Stable
internal class GestesDuParc(
    val service: ServiceDuParc,
    /** Une ligne saisie par erreur : l'administrateur seul la retire, comme le serveur l'exige. */
    val administrateur: Boolean,
    /** La correction garde son échec sous les yeux ; la suppression dit le sien. */
    val envoi: Envoi,
    private val suppression: Envoi,
    private val avis: AvisDuGeste,
    private val r: Resources,
    private val ouvert: MutableState<String?>,
    /** Le parc a changé : il se relit ; l'accès corrigé, tel que le serveur le rend, ou `null` s'il n'est plus. */
    private val ecrit: (AccesDuParc?) -> Unit,
) {
    private var connu: AccesDuParc? = null

    /** Celui dont on demande s'il faut le supprimer. */
    var aSupprimer by mutableStateOf<AccesDuParc?>(null)

    fun corriger(acces: AccesDuParc) {
        connu = acces
        ouvert.value = acces.id
    }

    /** L'accès ouvert, tel que la liste le dit, ou tel qu'on l'a connu si elle se relit. */
    fun aCorriger(parc: List<AccesDuParc>): AccesDuParc? = ouvert.value?.let { id ->
        parc.firstOrNull { it.id == id }?.also { connu = it } ?: connu?.takeIf { it.id == id }
    }

    fun fermer() {
        ouvert.value = null
        envoi.oublier()
    }

    fun enregistrer(acces: AccesDuParc, saisie: SaisieAcces) = envoi.lancer(effacer = true) {
        val corrige = service.corriger(acces.type, acces.numero, saisie)
        fermer()
        ecrit(corrige.lu(acces.type))
    }

    fun supprimer(acces: AccesDuParc) = suppression.lancer(echec = { avis.dire(it.phrase(r), TonAvis.Erreur) }) {
        service.supprimer(acces.type, acces.numero)
        avis.dire(r.getString(R.string.acces_supprime))
        ecrit(null)
    }

    /** Une suppression est partie : pas d'autre en attendant. */
    val enSuppression: Boolean get() = suppression.enCours
}

@Composable
internal fun rememberGestesDuParc(contexte: ContexteOnglet, ecrit: (AccesDuParc?) -> Unit): GestesDuParc {
    val envoi = rememberEnvoi()
    val suppression = rememberEnvoi()
    val r = LocalResources.current
    val ouvert = rememberSaveable { mutableStateOf<String?>(null) }
    val suite by rememberUpdatedState(ecrit)
    return remember(contexte.session, contexte.droits.administrateur, envoi, suppression, r) {
        GestesDuParc(ServiceDuParcApi(contexte.session), contexte.droits.administrateur, envoi, suppression, contexte.avis, r, ouvert) { suite(it) }
    }
}

/** Le crayon du conseil et la corbeille de l'administrateur, au pied de la carte d'un accès (`TableParcAcces.svelte`). */
@Composable
internal fun GestesDUnAcces(acces: AccesDuParc, gestes: GestesDuParc) {
    val couleurs = LocalCouleurs.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Geste(R.string.acces_corriger_celui_ci, Icons.Outlined.Edit, couleurs.primary, ReperesDuParc.corriger(acces.id)) { gestes.corriger(acces) }
        if (gestes.administrateur) {
            Geste(R.string.demandes_supprimer_titre, Icons.Outlined.Delete, couleurs.danger, ReperesDuParc.supprimer(acces.id), !gestes.enSuppression) { gestes.aSupprimer = acces }
        }
    }
}

@Composable
private fun Geste(libelle: Int, icone: ImageVector, teinte: Color, repere: String, libre: Boolean = true, faire: () -> Unit) {
    val geste = gesteEnLigne(libre)
    IconButton(onClick = faire, modifier = geste.modifier.testTag(repere), enabled = geste.actif) {
        Icon(icone, contentDescription = stringResource(libelle), tint = if (geste.actif) teinte else LocalCouleurs.current.textMuted)
    }
}

/** La feuille de correction et la question de la suppression, au-dessus de la liste. */
@Composable
internal fun FeuillesDuParc(parc: List<AccesDuParc>, gestes: GestesDuParc) {
    gestes.aCorriger(parc)?.let { FeuilleCorrigerAcces(it, gestes) }
    gestes.aSupprimer?.let { acces ->
        ConfirmationDeGeste(
            stringResource(R.string.acces_supprimer_titre, acces.typeLu, acces.code), stringResource(R.string.acces_supprimer_texte),
            stringResource(R.string.espacecs_supprimer), ReperesDuParc.SUPPRIMER_CONFIRMER, { gestes.aSupprimer = null },
        ) { gestes.supprimer(acces) }
    }
}
