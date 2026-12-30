// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.delay

/** Le délai avant de demander au serveur ce qu'une saisie désigne (celui de l'iOS). */
private const val PAUSE_RAPPROCHEMENT_MS = 350L

/** Le nom le plus court qui vaille une question : le serveur n'en cherche pas de plus court. */
private const val NOM_MIN = 2

/** Ce que l'écran demande : l'inscrit de ce prénom et de ce NOM et, s'il faut `localiser`, le logement du NOM. */
data class QuestionRapprochement(val prenom: String?, val nom: String, val localiser: Boolean)

/**
 * Le lien d'une fiche de l'annuaire pendant sa saisie, comme le site et l'iOS (#811, coprofirst#4368) :
 * - le lien ENREGISTRÉ ne bouge pas, seul « Délier » l'ôte ; celui que la frappe a trouvé se retire
 *   à la frappe suivante, avant la question — « Jean » n'est pas « Jean-Baptiste », et le PUT garde
 *   le lien qu'on lui envoie ;
 * - le prénom ne dit rien du logement : il ne se redemande qu'à un nom saisi, jusqu'à sa réponse.
 *
 * [parPrenom] : la résidence relie par le prénom ET le nom. Avant, par le nom seul : le prénom n'y
 * demande rien, et l'écran ne dit pas qu'il en faut un.
 */
internal data class RapprochementEnSaisie(
    val prenom: String,
    val nom: String,
    val parPrenom: Boolean,
    private val enregistre: Int?,
    private val trouve: Int? = null,
    private val aLoger: Boolean = false,
    private val enAttente: Boolean = false,
) {
    val lien: Int? get() = enregistre ?: trouve

    /** La question que la saisie pose ; `null` à l'ouverture, une fois répondue, et sous deux lettres. */
    val question: QuestionRapprochement?
        get() = if (enAttente) QuestionRapprochement(prenom.trim().takeIf { parPrenom && it.isNotEmpty() }, nom.trim(), aLoger) else null

    /** Aucun inscrit de ce prénom et de ce nom : ne se dit qu'une fois la réponse reçue. */
    val sansInscrit: Boolean
        get() = parPrenom && lien == null && !enAttente && prenom.isNotBlank() && nom.trim().length >= NOM_MIN

    fun saisir(prenom: String, nom: String): RapprochementEnSaisie {
        val nomChange = nom != this.nom
        if (!nomChange && (!parPrenom || prenom == this.prenom)) return copy(prenom = prenom)
        return copy(prenom = prenom, nom = nom, trouve = null, aLoger = aLoger || nomChange, enAttente = nom.trim().length >= NOM_MIN)
    }

    fun repondre(reponse: Rapprochement) = copy(trouve = reponse.userId, aLoger = false, enAttente = false)

    fun delier() = copy(enregistre = null, trouve = null)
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

/** Ce que le serveur a rapproché de la saisie : l'inscrit lié et « Délier », ou qu'aucun ne l'est ; et le logement (conseil). */
@Composable
internal fun RapprochementServi(saisie: RapprochementEnSaisie, batiment: String?, delier: () -> Unit) {
    if (saisie.lien != null) {
        // Au très grand texte, « Délier » passe sous le lien.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            InscritLie(Modifier.testTag(ReperesEspaceCS.FEUILLE_INSCRIT_LIE))
            TextButton(onClick = delier, modifier = Modifier.heightIn(min = Mise.cible).testTag(ReperesEspaceCS.FEUILLE_DELIER)) {
                Text(stringResource(R.string.espacecs_annuaire_delier))
            }
        }
    } else if (saisie.sansInscrit) {
        LigneDeFiche(Icons.Outlined.LinkOff, stringResource(R.string.espacecs_annuaire_aucun_inscrit), Modifier.testTag(ReperesEspaceCS.FEUILLE_AUCUN_INSCRIT))
    }
    batiment?.takeIf { it.isNotBlank() }?.let {
        LigneDeFiche(Icons.Outlined.Apartment, stringResource(R.string.annuaire_bat, it), Modifier.testTag(ReperesEspaceCS.FEUILLE_LOGEMENT))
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
