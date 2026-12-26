// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.ArriveeSaisie
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.Chargeur
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.LigneFiche
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.SqueletteEstompe
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService

/**
 * Ce qu'une personne a dit de son arrivée ou de son achat, lu par le CONSEIL (`ArriveeDuCompte.svelte`, comme l'iOS) :
 * à la validation de son compte et sur sa fiche. L'état vit au-dessus de l'écran qui le montre.
 */
@Stable
class ArriveeDuCompte(
    private val service: ServiceArrivees,
    val compte: Int,
    val questions: QuestionsDArrivee,
    val chargeur: Chargeur<ArriveeDeclaree>,
) {
    private var coches by mutableStateOf(emptySet<Int>())

    /** Les réponses ; `null` : pas encore lues, ou illisibles. */
    val lue: ArriveeDeclaree? get() = (chargeur.etat as? EtatChargement.Pret)?.valeur

    /**
     * Les lots de la société que le conseil dit être à cette personne : aucun d'avance. La société corrigée en propose
     * d'autres : une case qui ne se voit plus ne part pas.
     */
    val retenus: Set<Int> get() = lue?.lotsDeSociete.orEmpty().map { it.ligne }.filter { it in coches }.toSet()

    fun retenir(ligne: Int, retenu: Boolean) {
        coches = if (retenu) coches + ligne else coches - ligne
    }

    /**
     * Compléter sur les réponses LUES à l'ouverture de la feuille (`version`) : si la personne a répondu depuis, le
     * serveur refuse, et la feuille rouverte montre les nouvelles.
     */
    suspend fun completer(saisie: ArriveeSaisie, version: String) = try {
        poser(service.completer(compte, saisie, version))
    } catch (refus: ErreurService.Refus) {
        relire()
        throw refus
    }

    suspend fun traiter(bien: Int?) = poser(service.traiter(compte, bien))

    suspend fun rattacher() = poser(service.confirmerSociete(compte, retenus))

    /** Rattacher, une fois faite la validation du compte : elle est acquise, un échec se dit sans la défaire. */
    suspend fun rattacherOuDire(ressources: Resources): PhraseAvis = try {
        rattacher()
        PhraseAvis(ressources.getString(R.string.arrivee_societe_rattachee))
    } catch (e: ErreurService) {
        PhraseAvis(ressources.getString(R.string.arrivee_societe_non_rattachee, e.phrase(ressources)), TonAvis.Avertissement)
    }

    private suspend fun relire() = try {
        poser(service.lire(compte))
    } catch (_: ErreurService) {
        // Le refus se dit ; les réponses d'avant restent à l'écran.
    }

    private fun poser(neuve: ArriveeDeclaree) {
        chargeur.etat = EtatChargement.Pret(neuve)
    }
}

/** `null` : la résidence ne sert pas l'arrivée déclarée (`service`), ou ce profil n'a pas de question. */
@Composable
fun rememberArriveeDuCompte(service: ServiceArrivees?, compte: Int, statut: String, cle: Any? = Unit): ArriveeDuCompte? {
    val questions = remember(statut) { QuestionsDArrivee.de(statut) }
    if (service == null || questions.aucune) return null
    val chargeur = rememberChargement({ service.lire(compte) }, compte to cle)
    return remember(chargeur) { ArriveeDuCompte(service, compte, questions, chargeur) }
}

/**
 * Les réponses, « non précisé » compris, et « Compléter » — sauf pour un compte fermé (`modifiable`), où le serveur
 * refuse une réponse de plus. Des réponses illisibles se disent et ne bloquent rien autour. `enregistre` : la feuille
 * refermée sur des réponses enregistrées.
 */
@Composable
fun ReponsesDuCompte(arrivee: ArriveeDuCompte, modifiable: Boolean = true, enregistre: () -> Unit = {}) {
    var aCompleter by remember { mutableStateOf<ArriveeDeclaree?>(null) }
    when (val etat = arrivee.chargeur.etat) {
        EtatChargement.EnCours -> SqueletteEstompe { LigneFiche(stringResource(R.string.arrivee_biens), FormatsDuSite.TIRET) }
        is EtatChargement.Echec -> Column(Modifier.testTag(ReperesArrivee.ILLISIBLE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Note(stringResource(R.string.arrivee_illisible))
            MessageErreur(etat.erreur, reessayer = arrivee.chargeur::reessayer)
        }
        is EtatChargement.Pret -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LignesDArrivee(etat.valeur, arrivee.questions, pourLeConseil = true)
            if (modifiable) {
                val geste = gesteEnLigne()
                TextButton({ aCompleter = etat.valeur }, geste.modifier.testTag(ReperesArrivee.COMPLETER), geste.actif) {
                    Text(stringResource(R.string.arrivee_completer))
                }
            }
        }
    }
    aCompleter?.let { lue ->
        FeuilleArrivee(arrivee.questions, lue, parLeConseil = true, fermer = { aCompleter = null }) { saisie ->
            arrivee.completer(saisie, lue.version)
            enregistre()
        }
    }
}

/** Les réponses relues (`RecapArrivee.svelte`), une ligne chacune. */
@Composable
fun LignesDArrivee(lue: ArriveeDeclaree, questions: QuestionsDArrivee, pourLeConseil: Boolean) {
    val ressources = LocalResources.current
    lue.lignes(questions, pourLeConseil) { ressources.getString(it) }.forEach { LigneFiche(stringResource(it.libelle), it.valeur) }
}

/**
 * Les lots que le fichier du syndic met au nom de la société déclarée (`LignesDeSociete.svelte`) : proposés, le nom du
 * fichier à côté, jamais cochés d'avance — c'est le conseil qui confirme.
 */
@Composable
fun LotsDeLaSociete(arrivee: ArriveeDuCompte) {
    val lots = arrivee.lue?.lotsDeSociete.orEmpty()
    if (lots.isEmpty()) return
    Note(stringResource(R.string.arrivee_societe_question))
    lots.forEach { lot ->
        LigneACocher(lot.nomDuLot + Separateur.tiret + lot.nomDuFichier, lot.ligne in arrivee.retenus, Modifier.testTag(ReperesArrivee.ligne(lot.ligne))) {
            arrivee.retenir(lot.ligne, it)
        }
    }
}
