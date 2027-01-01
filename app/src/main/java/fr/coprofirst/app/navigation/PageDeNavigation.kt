// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.app.commun.LangueDeLInterface.selon
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Une page de navigation du site (`PagesParDefaut`, générée), comme l'iOS. */
data class PageDeNavigation(
    val id: String,
    val route: String,
    val libelle: String,
    val titre: String,
    /** Le nom Lucide de son icône (`Pictogrammes`). */
    val icone: String,
    /** Son public au menu (`acces` de la table `pages`, #333) ; `null` hors du menu (Profil, À propos, la cloche). */
    val acces: String? = null,
    /**
     * Les mots du site, en français, que `page_config_<id>` reprend quand l'administration n'a rien
     * renommé (#474) : une surcharge égale au défaut n'est pas un renommage, dans toutes les langues.
     */
    val libelleSource: String = libelle,
    val titreSource: String = titre,
) {
    /**
     * Réservée à une partie des comptes (conseil syndical, administration, aidants) : aucune ne se relit hors ligne, aucun
     * fichier de `/uploads/` qu'elle montre ne se garde (#873, la règle de l'iOS). Hors du menu, rien n'est réservé : la fiche d'un
     * dossier garde ses photos.
     */
    val reservee: Boolean get() = acces != null && acces !in PUBLICS_QUI_GARDENT

    private companion object {
        val PUBLICS_QUI_GARDENT = setOf("tous", "resident")
    }
}

/** Ce que l'administration a écrit pour une page (`page_config_<id>` de GET /config). */
@Serializable
data class SurchargePage(val navLabel: String? = null, val titre: String? = null) {
    companion object {
        /** Lue depuis le JSON servi ; `null` s'il est illisible. */
        fun lire(json: String?): SurchargePage? {
            val objet = runCatching { Json.parseToJsonElement(json ?: return null) as? JsonObject }.getOrNull() ?: return null
            fun texte(cle: String) = (objet[cle] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
            return SurchargePage(texte("navLabel"), texte("titre"))
        }
    }
}

/**
 * Les libellés courts de la barre du bas, comme l'iOS (`LibellesBarre`), à la langue de
 * l'interface (#470) — lus par du code de données, sans ressources. Les autres viennent des tables
 * générées, dans la langue de l'interface à chaque lecture (#474) : `Installation.pages` les relit.
 */
object LibellesBarre {
    const val ID_FIL = "tableau-de-bord"
    private val courts: Map<String, String>
        get() = mapOf(
            ID_FIL to PagesParDefaut.TITRE_DU_FIL,
            "residence" to selon("Résidence", "Residence"),
            "mes-demandes" to selon("Dossiers", "Cases"),
            "mon-lot" to selon("Accès", "Access"),
        )

    /** Le libellé écrit par l'administration s'il diffère du défaut, sinon le court, sinon le défaut. */
    fun libelle(defaut: PageDeNavigation, surcharge: SurchargePage?): String {
        surcharge?.navLabel?.takeIf { it != defaut.libelleSource }?.let { return it }
        surcharge?.titre?.takeIf { it != defaut.titreSource }?.let { return it }
        return courts[defaut.id] ?: defaut.libelle
    }
}

/** L'ordre de la barre, réglé par l'administration (`pages_order`), comme l'iOS (`OrdrePages`). */
object OrdrePages {
    /** Les pages dans l'ordre servi ; celles qu'il ne nomme pas suivent, dans l'ordre par défaut. */
    fun ordonner(
        pages: List<PageDeNavigation>,
        ordre: List<String>?,
        surcharges: Map<String, SurchargePage>,
    ): List<PageDeNavigation> {
        val restantes = pages.toMutableList()
        val rangees = (ordre ?: emptyList()).mapNotNull { id ->
            restantes.firstOrNull { it.id == id }?.also { restantes.remove(it) }
        }
        return (rangees + restantes).map { defaut ->
            val surcharge = surcharges[defaut.id]
            defaut.copy(libelle = LibellesBarre.libelle(defaut, surcharge), titre = surcharge?.titre?.takeIf { it != defaut.titreSource } ?: defaut.titre)
        }
    }

    /**
     * L'accueil de la barre, écrit une fois (#333, comme `OrdrePages.accueil` de l'iOS) : le fil
     * s'il est dans la barre, sinon la première page servie ; `null` sur une barre vide, qui
     * ouvre le Profil (le compte technique n'a qu'Admin, un compte sans public n'a rien).
     */
    fun accueil(barre: List<PageDeNavigation>): String? =
        (barre.firstOrNull { it.id == LibellesBarre.ID_FIL } ?: barre.firstOrNull())?.id

    /** `pages_order` servi : un tableau JSON, ou des identifiants séparés par des virgules. */
    fun lire(valeur: String?): List<String>? {
        if (valeur.isNullOrEmpty()) return null
        val json = runCatching { Json.parseToJsonElement(valeur) as? JsonArray }.getOrNull()
        if (json != null) return json.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        return valeur.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
}
