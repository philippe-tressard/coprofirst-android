// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.navigation.OngletVise

/** Ce que la LISTE des baux cherche et nomme (`baux-en-liste.ts`, coprofirst#4364) ; `GroupesDeBaux` regroupe par personne. */
object BauxEnListe {
    /**
     * Les personnes qui répondent à la recherche, chacune avec TOUS ses lots : n'en garder que le lot trouvé ferait croire qu'elle n'en
     * loue qu'un. Un téléphone se cherche comme il est écrit ou par ses chiffres seuls. `lieux` : le nom de chaque lot.
     */
    fun chercher(groupes: List<GroupesDeBaux.Groupe>, lieux: Map<Int, String>, recherche: String): List<GroupesDeBaux.Groupe> =
        if (recherche.isBlank()) {
            groupes
        } else {
            groupes.filter { groupe -> Recherche.contientTousLesMots(groupe.baux.flatMap { champs(it, lieux) }, recherche) }
        }

    private fun champs(bail: Bail, lieux: Map<Int, String>) = listOf(
        bail.locataireNomServi, bail.bailleurNom, lieux[bail.lotId], bail.locataireEmail, bail.locataireTelephone,
        bail.locataireTelephone?.filter(Char::isDigit),
    )

    /** Les bailleurs de ces baux ; `null` : le serveur n'en sert aucun (plus ancien), il ne s'en dit rien. */
    fun bailleurs(baux: List<Bail>): Bailleurs? {
        if (baux.all { it.bailleurNom == null }) return null
        val tous = baux.map { it.bailleurNom.orEmpty() }.distinct()
        return Bailleurs(tous.filter { it.isNotEmpty() }, parLot = tous.size > 1)
    }

    /** `noms` : ceux qu'on connaît, vide si personne ; `parLot` : les lots n'ont pas tous le même, chacun dit le sien. */
    data class Bailleurs(val noms: List<String>, val parLot: Boolean)
}

/** Le choix « replié à la main » d'un accordéon ; les identifiants servis commencent à 1. */
const val REPLIE = 0

/**
 * L'élément ouvert d'un accordéon (`ouvertOuSeul`, `accordeon.ts`) : celui qu'on a choisi, sinon le SEUL de sa liste, qui s'ouvre sans
 * geste. `choix` : `null` tant que personne n'a touché, [REPLIE] quand la personne a replié — on ne rouvre pas ce qu'elle a fermé. Un
 * choix qui n'est plus dans la liste (filtrée, relue) vaut « pas de choix ».
 */
fun <E> ouvertOuSeul(liste: List<E>, choix: Int?, est: (E, Int) -> Boolean): E? {
    if (choix == REPLIE) return null
    return choix?.let { id -> liste.firstOrNull { est(it, id) } } ?: liste.singleOrNull()
}

/**
 * Ce que la liste des baux retient : le sous-onglet, la recherche et la section ouverte, une à la fois. Il vit au-dessus du chargement,
 * pour survivre à une relecture et laisser « Nouveau locataire » montrer ce qu'il vient de créer. On retient le BAIL ouvert ET la clé de
 * la personne : corriger son nom change la clé, terminer un de ses baux retire le bail — l'autre la retrouve.
 */
@Stable
class EtatDesBaux(archives: Boolean, recherche: String = "", choisi: Int? = null, private var cle: String? = null) {
    var archives by mutableStateOf(archives)
        private set
    var recherche by mutableStateOf(recherche)
        private set
    private var choisi by mutableStateOf(choisi)

    fun voir(valeur: Boolean) {
        if (valeur != archives) rouvrirLaSeule()
        archives = valeur
    }

    fun chercher(texte: String) {
        if (texte != recherche) rouvrirLaSeule()
        recherche = texte
    }

    /** « Replié à la main » vaut pour la liste qu'on regardait : une autre recherche, un autre sous-onglet, et la seule s'ouvre. */
    private fun rouvrirLaSeule() {
        if (choisi == REPLIE) choisi = null
    }

    fun ouverte(groupes: List<GroupesDeBaux.Groupe>): GroupesDeBaux.Groupe? =
        ouvertOuSeul(groupes, choisi) { groupe, bail -> groupe.cle == cle || groupe.baux.any { it.id == bail } }

    fun basculer(groupe: GroupesDeBaux.Groupe, ouverte: Boolean) {
        choisi = if (ouverte) REPLIE else groupe.baux.first().id
        cle = if (ouverte) null else groupe.cle
    }

    /** Le bail que le conseil vient de créer : la recherche se vide et sa section s'ouvre. */
    fun montrer(bail: Bail) {
        recherche = ""
        choisi = bail.id
        cle = bail.cleLocataire
    }

    companion object {
        val Saver = listSaver<EtatDesBaux, Any?>(
            save = { listOf(it.archives, it.recherche, it.choisi, it.cle) },
            restore = { EtatDesBaux(it[0] as Boolean, it[1] as String, it[2] as Int?, it[3] as String?) },
        )
    }
}

/** L'état de la liste ; `vise` : l'alerte d'un lot rendu l'ouvre sur ses Archives, où le motif se lit (#770). */
@Composable
fun rememberEtatDesBaux(vise: OngletVise? = null): EtatDesBaux =
    rememberSaveable(vise, saver = EtatDesBaux.Saver) { EtatDesBaux(vise?.sous == SOUS_ONGLET_ARCHIVES) }

/** Le sous-onglet « Archives » des baux, tel que le site le nomme (`OngletsDuSite.sousOnglets`). */
private const val SOUS_ONGLET_ARCHIVES = "archives"
