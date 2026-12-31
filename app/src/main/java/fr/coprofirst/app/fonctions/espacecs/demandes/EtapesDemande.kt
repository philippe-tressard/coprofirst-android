// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.api.modeles.EtapeFaite
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.BoutonPleinDestructif
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.acces.etapeDite
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur

/**
 * Les étapes, dans l'ordre du serveur (`EtapesDemande.svelte`, #812) : ce qui est fait, par qui et quand ; l'étape à faire, ouverte ;
 * ce qui suivra. L'ordre est imposé — on ne facture pas un badge qui n'est pas remis. Une étape née depuis se fait sur le site.
 */
@Composable
internal fun EtapesDemande(demande: DemandeDetail, gestes: GestesDemandes, sur: SurDemande) {
    val reprise = gestes.vue.reprise.takeIf { demande.etape != null }
    val courante = reprise ?: demande.etape?.value
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        demande.etapes.forEachIndexed { rang, etape ->
            val ouverte = etape.cle.value == courante
            Row(
                Modifier.fillMaxWidth().testTag(ReperesDemandes.etape(demande.id, etape.cle.value)),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Rang(rang + 1, faite = etape.faitLe != null, ouverte = ouverte)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TitreDeLEtape(demande, etape, rang + 1, sur.nomIci)
                    // Un geste fait, un stock qui change là où l'on y puise : la saisie repart de ce que le serveur vient de rendre.
                    val puises = demande.disponibles.takeIf { etape.cle.value == Etape.Stock.code }
                    if (ouverte) key(demande.id, etape.cle, reprise, puises, demande.codes) { UneEtape(demande, etape, gestes, sur) }
                }
            }
        }
    }
}

@Composable
private fun UneEtape(demande: DemandeDetail, etape: EtapeFaite, gestes: GestesDemandes, sur: SurDemande) {
    val geste = GesteDEtape(demande, gestes)
    when (Etape.de(etape.cle.value)) {
        Etape.Ancien -> EtapeAncien(geste, sur.nomIci)
        Etape.Stock -> EtapeStock(geste)
        Etape.Affectation -> EtapeAffectation(geste, sur.nomIci)
        Etape.Site -> EtapeSite(geste)
        Etape.Remise -> EtapeRemise(geste, sur.moi)
        Etape.Facturation -> EtapeFacturation(geste)
        null -> RenvoiAuSite(ReplisServis.VALEUR, sur.lienDuSite, ReperesDemandes.geste("site"))
    }
}

/** Le numéro de l'étape, ou sa coche ; dit par le titre au lecteur d'écran. */
@Composable
private fun Rang(rang: Int, faite: Boolean, ouverte: Boolean) {
    val c = LocalCouleurs.current
    val fond = if (faite) c.successFond else if (ouverte) c.primaryPlein else c.border
    Box(Modifier.size(26.dp).background(fond, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (faite) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = c.successTexte, modifier = Modifier.size(16.dp))
        } else {
            Text(FormatsDuSite.nombre(rang), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = if (ouverte) c.surPlein else c.text)
        }
    }
}

@Composable
private fun TitreDeLEtape(demande: DemandeDetail, etape: EtapeFaite, rang: Int, nomIci: String) {
    val rangDit = etapeDite(rang, demande.etapes.size)
    Column(Modifier.semantics(mergeDescendants = true) { heading(); stateDescription = rangDit }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(titreDeLEtape(Etape.de(etape.cle.value), demande, nomIci), style = MaterialTheme.typography.titleSmall, color = LocalCouleurs.current.text)
        val faite = etape.faitLe ?: return@Column
        val codes = when (Etape.de(etape.cle.value)) {
            Etape.Stock -> demande.codes
            Etape.Ancien -> demande.anciens.orEmpty().map { it.code }
            else -> emptyList()
        }
        Note(
            listOfNotNull(stringResource(R.string.demandes_fait_le, FormatsDuSite.date(faite.toInstant())), etape.faitPar, codes.joinToString(", ").ifEmpty { null })
                .joinToString(Separateur.point),
        )
    }
}

/** Deux affectations se suivent, ici puis là où le badge se programme : chacune nomme son site (`titreEtape`). */
@Composable
private fun titreDeLEtape(etape: Etape?, demande: DemandeDetail, nomIci: String): String = when (etape) {
    Etape.Ancien -> stringResource(R.string.demandes_titre_ancien)
    Etape.Stock -> stringResource(R.string.demandes_titre_stock)
    Etape.Affectation -> stringResource(R.string.demandes_titre_affecter, nomIci)
    Etape.Site -> when {
        demande.site.isNotBlank() -> stringResource(R.string.demandes_titre_affecter, demande.site)
        demande.type == TypeAcces.Vigik.code -> stringResource(R.string.demandes_titre_vigik)
        else -> stringResource(R.string.demandes_titre_telecommande)
    }
    Etape.Remise -> stringResource(R.string.demandes_titre_remise)
    Etape.Facturation -> stringResource(R.string.demandes_titre_facturation)
    null -> ReplisServis.VALEUR
}

/** Ce qu'une étape sait faire : jouer son geste, ou se remettre à plus tard — reprise, elle se referme ; à faire, la carte se replie. */
internal class GesteDEtape(val demande: DemandeDetail, val gestes: GestesDemandes) {
    private val reprise = gestes.vue.reprise != null

    fun jouer(repere: String, annonce: Resources.() -> String, geste: suspend ServiceDemandes.() -> DemandeDetail) =
        gestes.jouer(repere, demande.id, annonce, fait = { gestes.vue.reprise = null }, geste = geste)

    @Composable
    fun Pied(nom: String, libelle: String, actif: Boolean = true, valider: (String) -> Unit) = PiedDeGeste(
        gestes, nom, libelle, plusTard = { if (reprise) gestes.vue.reprise = null else gestes.vue.basculer(demande.id) },
        actif = actif, renoncer = if (reprise) R.string.annuler else R.string.mise_a_jour_plus_tard, valider = valider,
    )
}

/** Le pied d'un geste fait dans la carte (`GesteEnPlace.svelte`) : son verbe, puis de quoi y renoncer. `valider` reçoit son repère. */
@Composable
internal fun PiedDeGeste(
    gestes: GestesDemandes,
    nom: String,
    libelle: String,
    plusTard: () -> Unit,
    actif: Boolean = true,
    danger: Boolean = false,
    @StringRes renoncer: Int = R.string.annuler,
    valider: (String) -> Unit,
) {
    val repere = ReperesDemandes.geste(nom)
    val enLigne = gesteEnLigne(actif && gestes.enCours.let { it == null || it == repere })
    val modifier = enLigne.modifier.testTag(repere)
    val enCours = gestes.enCours == repere
    Column(Modifier.fillMaxWidth()) {
        if (danger) {
            BoutonPleinDestructif(libelle, modifier.fillMaxWidth(), enLigne.actif, enCours) { valider(repere) }
        } else {
            BoutonPlein(libelle, modifier, enLigne.actif, enCours) { valider(repere) }
        }
        TextButton(plusTard, Modifier.fillMaxWidth(), enabled = !enCours) { Text(stringResource(renoncer)) }
    }
}
