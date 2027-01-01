// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.session.ErreurService

/** Où en est un chargement. */
sealed interface EtatChargement<out T> {
    data object EnCours : EtatChargement<Nothing>
    data class Pret<T>(val valeur: T) : EtatChargement<T>
    data class Echec(val erreur: ErreurService) : EtatChargement<Nothing>
}

/**
 * Charger, puis montrer — jamais un écran blanc, comme l'iOS (`Chargement`) : le
 * squelette pendant le chargement, une phrase et « Réessayer » sur une erreur, le contenu
 * ensuite. `recharger` (donné au contenu) relance ; `cle` relance quand elle change.
 *
 * Le squelette est un rendu factice du contenu, estompé : il réserve la place, ne
 * répond pas au toucher, et le lecteur d'écran l'annonce « Chargement ». `enRetrait = false` : dans une
 * page qui tient déjà la marge, l'erreur s'aligne sur elle (#797). `hauteurAnimee = false` : le contenu prend sa hauteur
 * d'un coup ; animée, elle bornait le défilement pendant qu'un lien y cherchait sa cible, qui restait hors de l'écran (#840).
 */
@Composable
fun <T> Chargement(
    charger: suspend () -> T,
    modifier: Modifier = Modifier,
    cle: Any? = Unit,
    squelette: @Composable () -> Unit,
    enRetrait: Boolean = true,
    hauteurAnimee: Boolean = true,
    contenu: @Composable (valeur: T, recharger: () -> Unit) -> Unit,
) = Chargement(rememberChargement(charger, cle), modifier, squelette, enRetrait, hauteurAnimee, contenu)

/** Le même, d'un `chargeur` que l'appelant tient : une recherche servie le relance sans vider la liste (`Chargeur.relire`, #833). */
@Composable
fun <T> Chargement(
    chargeur: Chargeur<T>,
    modifier: Modifier = Modifier,
    squelette: @Composable () -> Unit,
    enRetrait: Boolean = true,
    hauteurAnimee: Boolean = true,
    contenu: @Composable (valeur: T, recharger: () -> Unit) -> Unit,
) {
    AnimatedContent(
        targetState = chargeur.etat,
        transitionSpec = { (fadeIn(tween(200)) togetherWith fadeOut(tween(120))).let { if (hauteurAnimee) it else it using null } },
        contentKey = { it::class },
        modifier = modifier,
        label = "chargement",
    ) { courant ->
        when (courant) {
            EtatChargement.EnCours -> SqueletteEstompe(squelette)
            is EtatChargement.Pret -> contenu(courant.valeur, chargeur::relire)
            is EtatChargement.Echec -> MessageErreur(courant.erreur, if (enRetrait) Modifier.padding(Mise.marge) else Modifier, reessayer = chargeur::reessayer)
        }
    }
}

/**
 * L'état d'un chargement et ses relances, pour qui le rend lui-même — une liste paresseuse, dont
 * chaque état est un élément (`chargementDOnglet`, #539) ; `Chargement` le rend en un bloc.
 */
class Chargeur<T> internal constructor() {
    var etat by mutableStateOf<EtatChargement<T>>(EtatChargement.EnCours)
        internal set
    internal var essai by mutableIntStateOf(0)
        private set

    /** Relit sans repasser par le squelette : le contenu reste jusqu'à la réponse. */
    fun relire() {
        essai++
    }

    /** Après une erreur : le squelette, puis la relecture. */
    fun reessayer() {
        etat = EtatChargement.EnCours
        essai++
    }
}

/**
 * Un geste sur ce que ce chargeur montre : un refus du serveur dit que cela a changé (« relisez-les ») — on relit sur place,
 * puis le refus se dit. Une panne, elle, ne dit rien de la liste : rien ne se relit. Si la relecture échoue, l'écran reste.
 */
internal suspend fun <V, T> Chargeur<V>.relireSiRefuse(lire: suspend () -> V, geste: suspend () -> T): T = try {
    geste()
} catch (refus: ErreurService.Refus) {
    try {
        etat = EtatChargement.Pret(lire())
    } catch (_: ErreurService) {
        // Le refus se dit ; ce qui était montré reste.
    }
    throw refus
}

/** Charge à la composition, puis à chaque `cle` nouvelle et à chaque relance. */
@Composable
fun <T> rememberChargement(charger: suspend () -> T, cle: Any? = Unit): Chargeur<T> {
    val chargeur = remember(cle) { Chargeur<T>() }
    LaunchedEffect(chargeur, chargeur.essai) {
        chargeur.etat = try {
            EtatChargement.Pret(charger())
        } catch (erreur: ErreurService) {
            EtatChargement.Echec(erreur)
        }
    }
    return chargeur
}

/** Le squelette d'un chargement : estompé, sans toucher, annoncé « Chargement » au lecteur d'écran. */
@Composable
fun SqueletteEstompe(squelette: @Composable () -> Unit) {
    val annonce = stringResource(R.string.chargement)
    Box(Modifier.alpha(0.35f).semantics(mergeDescendants = true) { contentDescription = annonce }) { squelette() }
}
