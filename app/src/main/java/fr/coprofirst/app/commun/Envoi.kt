// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import fr.coprofirst.app.session.EnvoisEnVol
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * La machine d'envoi d'un geste au serveur (#324) — une feuille de saisie, un formulaire, un
 * bouton de ligne : UN envoi à la fois, `enCours` le temps de l'envoi (pour `BoutonsFeuille`,
 * `BoutonPlein(enCours = …)`, le geste d'une feuille du profil), l'`ErreurService` gardée pour
 * l'écran (`envoi.erreur?.let { MessageErreur(it) }`), le drapeau rendu quoi qu'il arrive.
 * L'iOS l'écrit dans chaque feuille (`envoyer()` privé) ; ici elle s'écrit une fois,
 * `verifier-depot.sh` refuse le drapeau recopié.
 *
 * `lancer(action)` : `action` est la suite du succès, écrite par l'écran dans son ordre
 * (l'appel, puis l'avis, la fermeture…) ; elle lève une `ErreurService` pour dire l'échec.
 * Le drapeau se lève AVANT de partir, d'un seul tenant avec la garde du double envoi : deux
 * touchers dans la même image n'envoient qu'une fois.
 */
@Stable
class Envoi(private val portee: CoroutineScope) {
    private var tache: Job? = null

    /** Un envoi est parti et n'a pas encore répondu. */
    var enCours by mutableStateOf(false)
        private set

    /** L'échec du dernier envoi ; un envoi réussi l'efface, et `oublier`. */
    var erreur by mutableStateOf<ErreurService?>(null)
        private set

    /**
     * Envoyer, si rien n'est en cours (sinon : rien). `effacer` : l'erreur précédente
     * disparaît dès le départ — sinon elle reste à l'écran jusqu'au succès. `echec` : ce que
     * l'écran fait de plus d'une erreur (la dire par l'avis, remettre une case, un retour
     * haptique) ; elle est gardée dans `erreur` dans tous les cas.
     */
    fun lancer(effacer: Boolean = false, echec: (ErreurService) -> Unit = {}, action: suspend () -> Unit) {
        if (enCours) return
        enCours = true
        if (effacer) erreur = null
        EnvoisEnVol.parti()
        tache = portee.launch {
            try {
                action()
                erreur = null
            } catch (e: ErreurService) {
                erreur = e
                echec(e)
            } finally {
                enCours = false
            }
        }.also { it.invokeOnCompletion { EnvoisEnVol.rendu() } }
    }

    /** L'échec ne concerne plus ce qui s'affiche : la feuille s'est fermée, et son envoi, tenu par l'écran, lui survit (#812). Une feuille, un `Envoi`. */
    fun oublier() {
        erreur = null
    }

    /**
     * Arrêter l'envoi parti (#798), sans erreur à dire, et attendre qu'il soit VRAIMENT fini. `action` doit
     * savoir s'arrêter (`appelerInterruptible`), sinon l'attente dure la réponse.
     */
    suspend fun interrompre() {
        tache?.cancelAndJoin()
    }
}

/**
 * Les gestes tenus PAR ÉLÉMENT (#378) — une carte d'une file, une fiche de compte : `enCours` dit
 * l'élément dont le geste est parti, et seule sa carte attend ; les autres restent actives, comme
 * l'iOS (`enCours: Int?` de chaque file, `OngletATraiter.swift`, `DelegationsView.swift`). La clé
 * se pose avant l'appel et se rend quoi qu'il arrive ; la valeur et l'exception remontent telles
 * quelles à l'écran, qui les dit. Un état de file la porte par délégation
 * (`: GestesParElement<Int> by gestesParElement()`) ; un écran, par `remember { gestesParElement() }`.
 * `verifier-depot.sh` refuse la clé recopiée.
 */
interface GestesParElement<K : Any> {
    /** L'élément dont un geste est en cours ; `null` : aucun. */
    val enCours: K?

    /** `faire` pour l'élément `cle`, sa clé posée le temps du geste. */
    suspend fun <T> geste(cle: K, faire: suspend () -> T): T
}

fun <K : Any> gestesParElement(): GestesParElement<K> = ClesDeGeste()

@Stable
private class ClesDeGeste<K : Any> : GestesParElement<K> {
    override var enCours by mutableStateOf<K?>(null)
        private set

    override suspend fun <T> geste(cle: K, faire: suspend () -> T): T {
        enCours = cle
        try {
            return faire()
        } finally {
            enCours = null
        }
    }
}

/**
 * L'état d'une feuille qui envoie (#504) : tant que son geste tourne, ni le glissé, ni le toucher
 * hors d'elle ne la ferment (et son `onDismissRequest` attend aussi, `if (!envoi.enCours)`).
 * Fermée, elle emporterait sa portée, et le geste avec elle, sans rien dire — ni la réponse, ni
 * l'annonce, ni l'échec. Comme l'iOS (`interactiveDismissDisabled(envoi)`) ; « Annuler » de
 * `BoutonsFeuille` se grise de même. `retenue` : la fermer se confirme ailleurs (une saisie entamée).
 * L'état lu à chaque geste, jamais figé : la feuille n'est pas recréée quand il change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberEtatDeFeuille(enCours: Boolean, retenue: Boolean = false): SheetState {
    val bloquee by rememberUpdatedState(enCours || retenue)
    return rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !bloquee })
}

/**
 * L'envoi d'un écran, lié à sa composition : il s'annule quand l'écran se quitte. Une rotation, un pli, un thème ou une taille de texte
 * qui change ne le quittent pas (#817) : l'activité ne se recrée pas (`configChanges` du manifeste) ; la langue la recrée, mais attend la réponse (`apresLesEnvois`, #823). Ce que
 * tourner déplacerait (la fiche qu'une liste tient, la liste d'à côté) attend la réponse à sa place (`dispositionTenue`, #823).
 */
@Composable
fun rememberEnvoi(): Envoi {
    val portee = rememberCoroutineScope()
    return remember(portee) { Envoi(portee) }
}
