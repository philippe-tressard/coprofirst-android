// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import fr.coprofirst.app.commun.texte.ReplisServis

/** Le libellé et la pastille d'un statut ou d'un rôle (`ATTRIBUTS_STATUT`, `ATTRIBUTS_ROLE`, générés). */
data class AttributRole(val libelle: String, val badge: String, val abrege: String? = null)

/** Une option du thème de l'appareil (`OPTIONS_THEME`, générée). */
data class OptionTheme(val valeur: String, val libelle: String, val description: String)

/**
 * Le libellé d'un statut ou d'un rôle servi, comme l'iOS (`RolesUtilisateur.libelleStatut`,
 * `libelleRole`) : sa table, puis les libellés hérités, puis l'autre table ; une clé
 * inconnue se dit par la phrase de repli (`ReplisServis`, #430), en gris — jamais le code.
 */
object Roles {
    fun statut(valeur: String): LibelleTeinte =
        teinte(valeur, TablesCommunes.statuts, TablesCommunes.roles, ReplisServis.STATUT)

    fun role(valeur: String): LibelleTeinte =
        teinte(valeur, TablesCommunes.roles, TablesCommunes.statuts, ReplisServis.ROLE)

    /** Le libellé court d'un statut (`abrege`), sinon son libellé. */
    fun statutAbrege(valeur: String): String = TablesCommunes.statuts[valeur]?.let { it.abrege ?: it.libelle } ?: statut(valeur).libelle

    /**
     * Les pastilles d'un compte, comme l'en-tête de l'accueil et le Profil de l'iOS
     * (`rolesAffiches`) : le statut (s'il est connu), puis les rôles mis en avant qu'il
     * porte, dans l'ordre de la table, sans doublon.
     */
    fun affiches(statut: String?, roles: Collection<String>): List<LibelleTeinte> {
        val pastilles = mutableListOf<LibelleTeinte>()
        if (statut != null && statut in TablesCommunes.statuts) pastilles += statut(statut)
        TablesCommunes.rolesMisEnAvant.filter { it in roles }.forEach { pastilles += role(it) }
        return pastilles.distinctBy { it.libelle }
    }

    /** Les statuts qu'un compte peut demander, avec leur libellé (`STATUTS_DEMANDABLES`). */
    val demandables: List<Pair<String, LibelleTeinte>>
        get() = TablesCommunes.statutsDemandables.map { it to statut(it) }

    private fun teinte(valeur: String, table: Map<String, AttributRole>, autre: Map<String, AttributRole>, repli: String): LibelleTeinte {
        table[valeur]?.let { return LibelleTeinte(it.libelle, it.badge) }
        TablesCommunes.libellesHerites[valeur]?.let { return LibelleTeinte.brut(it) }
        autre[valeur]?.let { return LibelleTeinte(it.libelle, it.badge) }
        return LibelleTeinte.brut(repli)
    }
}
