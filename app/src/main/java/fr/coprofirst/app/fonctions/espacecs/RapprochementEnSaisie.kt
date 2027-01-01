// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.delay

/** Le délai avant de demander au serveur ce qu'une saisie désigne (celui de l'iOS). */
private const val PAUSE_RAPPROCHEMENT_MS = 350L

/** Le nom le plus court qui vaille une question : le serveur n'en cherche pas de plus court. */
private const val NOM_MIN = 2

/**
 * Ce que l'écran demande : l'inscrit de ce prénom et de ce NOM et, s'il faut `localiser`, le logement du NOM ; et si `lie`,
 * l'inscrit auquel la fiche est déjà liée, est encore cette personne.
 */
data class QuestionRapprochement(val prenom: String?, val nom: String, val localiser: Boolean, val lie: Int? = null)

/**
 * Le lien d'une fiche de l'annuaire pendant sa saisie, comme le site et l'iOS (#811, coprofirst#4368) :
 * - le lien ENREGISTRÉ ne bouge pas, seul « Délier » l'ôte ; celui que la frappe a trouvé se retire
 *   à la frappe suivante, avant la question — « Jean » n'est pas « Jean-Baptiste », et le PUT garde
 *   le lien qu'on lui envoie ;
 * - le prénom ne dit rien du logement : il ne se redemande qu'à un nom saisi, jusqu'à sa réponse ;
 * - « Délier » vaut pour le nom affiché : retapé, il se cherche de nouveau — c'est ainsi qu'une fiche change de personne (#825) ;
 * - une fiche liée qui ne ressemble plus à son inscrit garde le lien, donc sa photo : [aConfirmer], jusqu'au prochain changement
 *   de nom. Un écart déjà enregistré ne se redemande pas à l'ouverture.
 *
 * [parPrenom] : la résidence relie par le prénom ET le nom. Avant, par le nom seul : le prénom n'y
 * demande rien, et l'écran ne dit pas qu'il en faut un. [suivi] : elle sait qu'on a délié, et dit à qui la fiche est liée.
 */
internal data class RapprochementEnSaisie(
    val prenom: String,
    val nom: String,
    val parPrenom: Boolean,
    private val enregistre: Int?,
    private val trouve: Int? = null,
    private val aLoger: Boolean = false,
    private val enAttente: Boolean = false,
    val suivi: Boolean = false,
    /** « Prénom NOM » de l'inscrit lié, enregistré ou trouvé ; `null` d'une installation qui ne le nomme pas. */
    val inscrit: String? = null,
    /** Délié, et le nom n'a pas changé depuis : le serveur ne doit pas relier la fiche. */
    val retire: Boolean = false,
    private val aRevoir: Boolean = false,
    private val garde: Boolean = false,
) {
    val lien: Int? get() = enregistre ?: trouve

    /** La fiche reste liée à quelqu'un d'autre, et le conseil ne l'a pas encore choisi. */
    val aConfirmer: Boolean get() = suivi && lien != null && aRevoir && !garde

    /** La question que la saisie pose ; `null` à l'ouverture, une fois répondue, et sous deux lettres. */
    val question: QuestionRapprochement?
        get() = if (enAttente) QuestionRapprochement(prenom.trim().takeIf { parPrenom && it.isNotEmpty() }, nom.trim(), aLoger, enregistre.takeIf { suivi }) else null

    /** Ce qu'un enregistrement attend de savoir : la fiche LIÉE est-elle encore celle de son inscrit ? */
    val questionDuLien: QuestionRapprochement? get() = question?.takeIf { it.lie != null }

    /** Aucun inscrit de ce prénom et de ce nom : ne se dit qu'une fois la réponse reçue. */
    val sansInscrit: Boolean
        get() = parPrenom && lien == null && (retire || !enAttente) && prenom.isNotBlank() && nom.trim().length >= NOM_MIN

    fun saisir(prenom: String, nom: String): RapprochementEnSaisie {
        val nomChange = nom != this.nom
        if (!nomChange && (!parPrenom || prenom == this.prenom)) return copy(prenom = prenom)
        return copy(
            prenom = prenom, nom = nom, trouve = null, aLoger = aLoger || nomChange, enAttente = nom.trim().length >= NOM_MIN,
            inscrit = inscrit.takeIf { enregistre != null }, retire = false, garde = false,
        )
    }

    /** Un inscrit trouvé ne remplace pas le lien enregistré, et ne revient pas sur une fiche qu'on vient de délier. */
    fun repondre(reponse: Rapprochement): RapprochementEnSaisie {
        val neuf = reponse.userId.takeIf { enregistre == null && !retire }
        return copy(trouve = neuf, inscrit = if (neuf != null) reponse.inscrit else inscrit, aRevoir = reponse.lienARevoir, aLoger = false, enAttente = false)
    }

    /** Une installation qui ne sait pas qu'on a délié garde l'affichage d'avant. */
    fun delier() = copy(enregistre = null, trouve = null, inscrit = null, retire = suivi, aRevoir = false, garde = false)

    fun garder() = copy(garde = true)

    /** Le lien que le serveur vient d'enregistrer ; ce que le conseil a décidé en l'envoyant reste. */
    fun enregistree(fiche: Identite) = copy(enregistre = fiche.userId, trouve = null, inscrit = fiche.inscrit, aRevoir = fiche.lienARevoir)

    companion object {
        /** Une fiche à son ouverture : le lien tel qu'enregistré, et son écart, s'il en a un, déjà connu. */
        fun ouverte(fiche: Identite, session: SessionOuverte) = RapprochementEnSaisie(
            fiche.prenom.orEmpty(), fiche.nom.orEmpty(), session.installation.sert(VersionContrat.INSCRIT_PAR_PRENOM), enregistre = null,
            suivi = session.installation.sert(VersionContrat.LIEN_RETIRE),
        ).enregistree(fiche).garder()
    }
}

/**
 * Pose la question d'une saisie après une courte pause : seule la DERNIÈRE réponse compte (la
 * question d'avant est annulée). Un échec se tait, comme le site : le PUT refait le
 * rapprochement, rien ne se perd.
 */
@Composable
internal fun Rapprocher(
    saisie: RapprochementEnSaisie,
    rapprocher: suspend (QuestionRapprochement) -> Rapprochement,
    appliquer: (Rapprochement) -> Unit,
) {
    val question = saisie.question
    LaunchedEffect(question) {
        if (question == null) return@LaunchedEffect
        delay(PAUSE_RAPPROCHEMENT_MS)
        val trouve = try {
            rapprocher(question)
        } catch (_: ErreurService) {
            return@LaunchedEffect
        }
        appliquer(trouve)
    }
}

/** Une ligne discrète d'une fiche de l'annuaire : un tracé et ce qu'il dit. */
@Composable
internal fun LigneDeFiche(trace: ImageVector, texte: String, modifier: Modifier = Modifier) {
    val c = LocalCouleurs.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(trace, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(16.dp))
        Text(texte, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
    }
}
