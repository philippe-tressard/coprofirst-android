// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.validations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.GestesParElement
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.gestesParElement
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** La file chargée : comptes à valider, demandes d'accès ; `demandes` : celles qui se traitent pas à pas (#812), à la place des `commandes`. */
data class FileDeTravail(val comptes: List<CompteEnAttente>, val commandes: List<CommandeEnAttente>, val demandes: List<DemandeLigne>? = null)

/** Les deux lectures de la file, ensemble, comme l'iOS (`async let`). */
suspend fun ServiceValidations.file(): FileDeTravail = coroutineScope {
    val comptes = async { comptesEnAttente() }
    val demandes = async { demandesPasAPas() }
    val pasAPas = demandes.await()
    FileDeTravail(comptes.await(), if (pasAPas == null) commandesEnAttente() else emptyList(), pasAPas)
}

/** Plusieurs annonces en une phrase : le premier ton qui n'est pas un succès l'emporte. */
private fun List<PhraseAvis>.reunies(): PhraseAvis? = takeIf { it.isNotEmpty() }?.let { annonces ->
    PhraseAvis(annonces.joinToString(" ") { it.texte }, annonces.firstOrNull { it.ton != TonAvis.Succes }?.ton ?: TonAvis.Succes)
}

/**
 * La file de « Comptes & accès » et les quatre gestes du conseil, comme l'iOS
 * (`EtatComptesCS`). Un geste réussi retire l'élément de la file, comme le site ; un refus
 * (une `ErreurService` levée) garde la file, et l'écran dit la phrase du serveur.
 */
class EtatValidations(private val service: ServiceValidations, file: FileDeTravail, private val compteTraite: () -> Unit = {}) :
    GestesParElement<Int> by gestesParElement() {
    var comptes by mutableStateOf(file.comptes)
        private set
    var commandes by mutableStateOf(file.commandes)
        private set

    val demandes: List<DemandeLigne>? = file.demandes

    val groupeOffert: Boolean get() = service.groupeOffert

    /**
     * Valider, puis — case « Nouvel Arrivant » cochée — lancer l'accueil. Rend l'annonce du
     * SERVEUR avec son ton : un avertissement (« ⚠️ Aucun lot trouvé dans l'import ») reste
     * un avertissement. `texte` lit une phrase de l'app : celles de l'accueil parti, puis du message au groupe (#795). `rattacher` : les lots de la société
     * que le conseil a cochés (#737), après la validation et avant l'accueil ; il dit lui-même son échec, qui n'arrête rien.
     * `lots` : ceux au seul nom de famille qu'il dit être à elle (#771), qui partent AVEC la validation.
     */
    suspend fun valider(
        compte: CompteEnAttente,
        accueil: AccueilArrivant?,
        texte: (Int) -> String,
        lots: Set<Int>? = null,
        rattacher: (suspend () -> PhraseAvis)? = null,
    ): PhraseAvis? = geste(compte.id) {
        val annonce = service.traiterCompte(compte.id, valider = true, lots)
        sortir(compte)
        val rattachement = rattacher?.invoke()
        val accueilli = accueil?.let {
            val groupe = service.accueillir(compte.id, it)
            listOfNotNull(PhraseAvis(texte(R.string.espacecs_accueil_envoye)), groupe?.let { issue -> PhraseAvis(texte(issue.phrase), issue.ton) })
        }
        (listOfNotNull(annonce, rattachement) + accueilli.orEmpty()).reunies()
    }

    suspend fun rejeter(compte: CompteEnAttente) = geste(compte.id) {
        service.traiterCompte(compte.id, valider = false)
        sortir(compte)
    }

    /** Accepter (`codes` : ceux des badges remis, éventuellement aucun) ou refuser (`null`). */
    suspend fun traiter(commande: CommandeEnAttente, codes: List<String>?) = geste(commande.id) {
        service.traiterCommande(commande.id, codes)
        commandes = commandes.filterNot { it.id == commande.id }
    }

    /** Il a quitté la file, même si la suite de sa validation échoue : ce qui en dépend se relit. */
    private fun sortir(compte: CompteEnAttente) {
        comptes = comptes.filterNot { it.id == compte.id }
        compteTraite()
    }
}
