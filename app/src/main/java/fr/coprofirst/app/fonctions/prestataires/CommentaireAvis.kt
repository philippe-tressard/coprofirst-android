// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.prestataires

import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.AVANT_LIBRE
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.ENTRE_GROUPES
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.ENTRE_MOTIFS
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.FIN_DE_GROUPE
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.PREFIXE_FAIBLES
import fr.coprofirst.app.fonctions.prestataires.TablesNotations.PREFIXE_FORTS

/**
 * Le commentaire d'un avis tel que le site le COMPOSE et le RELIT (`notations.ts` :
 * `phraseGeneree`, `commentaireComplet`, `decomposerCommentaire`), comme l'iOS (`AvisSaisi`,
 * coprofirst-ios#260) : la phrase des cases cochées, puis le texte libre. Les motifs et la
 * forme de la phrase se lisent dans la table publiée (`TablesNotations`, `commentaireAvis`,
 * coprofirst#2816) — rien n'en est recopié ici.
 *
 * Le commentaire s'ENREGISTRE en français : il est la clé de la relecture (`decomposer`). Il se
 * LIT dans la langue du lecteur (`lu`, `commentaireLu` du site, coprofirst#3343, #483).
 */
object CommentaireAvis {
    /** « Points forts : a, b. Points faibles : c. » — dans l'ordre du site ; vide si rien n'est coché. */
    fun phrase(forts: Set<String>, faibles: Set<String>): String =
        composer(TablesNotations.pointsForts.filter { it in forts }, TablesNotations.pointsFaibles.filter { it in faibles })

    /** `phraseGeneree` du site : les groupes non vides, chaque pièce passée par `traduire`. */
    private fun composer(forts: List<String>, faibles: List<String>, traduire: (String) -> String = { it }): String =
        listOf(PREFIXE_FORTS to forts, PREFIXE_FAIBLES to faibles)
            .filter { it.second.isNotEmpty() }
            .joinToString(ENTRE_GROUPES) { (prefixe, motifs) ->
                traduire(prefixe) + motifs.joinToString(ENTRE_MOTIFS, transform = traduire) + FIN_DE_GROUPE
            }

    /**
     * Le commentaire tel que le lit le lecteur (`RENDU_COMMENTAIRE`, `commentaireLu` du site) :
     * en anglais, seule la première ligne, reconnue comme phrase générée, se réécrit — préfixes
     * et motifs traduits (`TablesNotations.renduAnglais`), dans l'ordre enregistré ; la suite,
     * saisie, se rend à l'octet. En français, ou si la table ne publie pas la règle (`rendu`
     * vide), le commentaire tel qu'enregistré.
     */
    fun lu(
        commentaire: String?,
        anglais: Boolean = LangueDeLInterface.anglais,
        rendu: Map<String, String> = TablesNotations.renduAnglais,
    ): String {
        val texte = commentaire.orEmpty()
        if (!anglais || rendu.isEmpty()) return texte
        val (forts, faibles) = motifs(texte) ?: return texte
        // La table générée couvre chaque pièce d'une phrase reconnue : préfixes et motifs des listes.
        return composer(forts, faibles, rendu::getValue) + texte.drop(texte.substringBefore(AVANT_LIBRE).length)
    }

    /**
     * Le libellé d'une case à cocher (`{$t(motif)}` de `FormulaireNotation.svelte`, #474) : le motif
     * traduit en anglais ; il s'enregistre en français, et la phrase générée qui le montre se lit,
     * comme au site, dans la langue de l'auteur (`SaisieAvis.apercu`, #521). Une table d'avant la règle
     * (`rendu` vide) : le motif tel quel.
     */
    fun motifLu(
        motif: String,
        anglais: Boolean = LangueDeLInterface.anglais,
        rendu: Map<String, String> = TablesNotations.renduAnglais,
    ): String = if (anglais && rendu.isNotEmpty()) rendu.getValue(motif) else motif   // la table couvre chaque motif

    /** Le commentaire enregistré : la phrase, puis le texte libre. */
    fun complet(phrase: String, libre: String): String =
        listOf(phrase, libre.trim()).filter { it.isNotEmpty() }.joinToString(AVANT_LIBRE)

    private val formePhrase = Regex(
        "^(?:" + Regex.escape(PREFIXE_FORTS) + "(.+?)" + Regex.escape(FIN_DE_GROUPE) + ")?\\s*" +
            "(?:" + Regex.escape(PREFIXE_FAIBLES) + "(.+?)" + Regex.escape(FIN_DE_GROUPE) + ")?$",
    )

    /**
     * Relit un commentaire enregistré : la première ligne n'est reprise comme phrase que si
     * CHACUN de ses motifs est dans les listes — sinon c'est un texte libre qui lui
     * ressemble, et il reste libre en entier.
     */
    fun decomposer(commentaire: String?): Decompose {
        val texte = commentaire.orEmpty()
        val (forts, faibles) = motifs(texte) ?: return Decompose(libre = texte)
        return Decompose(forts.toSet(), faibles.toSet(), if (AVANT_LIBRE in texte) texte.substringAfter(AVANT_LIBRE) else "")
    }

    /** Les motifs de la première ligne, dans l'ordre enregistré — `null` si elle n'est pas une phrase générée. */
    private fun motifs(texte: String): Pair<List<String>, List<String>>? {
        val trouve = formePhrase.find(texte.substringBefore(AVANT_LIBRE).trim()) ?: return null
        fun motifs(groupe: Int) = trouve.groups[groupe]?.value?.split(ENTRE_MOTIFS).orEmpty()
        val (forts, faibles) = motifs(1) to motifs(2)
        val reconnus = forts.size + faibles.size > 0 &&
            TablesNotations.pointsForts.containsAll(forts) && TablesNotations.pointsFaibles.containsAll(faibles)
        return if (reconnus) forts to faibles else null
    }

    /** Un commentaire relu : les cases qu'il cochait, et le texte libre qui suit. */
    data class Decompose(val forts: Set<String> = emptySet(), val faibles: Set<String> = emptySet(), val libre: String)
}
