// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fr.coprofirst.api.RECHERCHE_AFFAIRES_MINIMALE
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.delay

/**
 * La recherche SERVIE des dossiers, à la frappe — la liste des dossiers, le choix du dossier d'un avis, le fil (#835) :
 * sous le seuil du contrat, rien ne part ; au-delà, elle attend la fin du mot, puis demande. L'appelant lance `chercher`
 * d'un `LaunchedEffect` sur la frappe : une frappe neuve annule la précédente, la dernière réponse compte seule.
 */
@Stable
class RechercheServie<T : Any>(private val demander: suspend (String) -> T) {
    /** Ce que le serveur a répondu à `terme` : des `resultats`, ou l'`echec` qui en tient lieu. */
    data class Reponse<T : Any>(val terme: String, val resultats: T?, val echec: ErreurService? = null)

    /** La dernière réponse ; elle reste pendant qu'on en attend une autre. `null` : aucune recherche. */
    var reponse by mutableStateOf<Reponse<T>?>(null)
        private set
    var enCours by mutableStateOf(false)
        private set

    suspend fun chercher(frappe: String) {
        val terme = frappe.trim()
        if (terme.length < RECHERCHE_AFFAIRES_MINIMALE) {
            reponse = null
            enCours = false
            return
        }
        enCours = true
        delay(Recherche.DELAI_DE_FRAPPE_MS)
        reponse = try {
            Reponse(terme, demander(terme))
        } catch (e: ErreurService) {
            Reponse(terme, null, e)
        }
        enCours = false
    }
}
