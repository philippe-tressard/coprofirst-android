// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import fr.coprofirst.api.modeles.ArriveeSaisie
import fr.coprofirst.api.modeles.BienSaisi
import fr.coprofirst.api.modeles.NatureBien
import fr.coprofirst.app.commun.texte.nulSiVide
import java.time.LocalDate

/** Ce que l'écran tient des réponses : aucune n'est donnée d'avance, aucune n'est obligatoire. */
data class SaisieArrivee(
    val emmenage: Boolean? = null,
    val achat: Boolean? = null,
    val date: LocalDate? = null,
    val ancien: String = "",
    val aPlusieurs: Boolean? = null,
    val interphone: String = "",
    val enSociete: Boolean? = null,
    val societe: String = "",
    /** Les biens cochés, chacun avec ses numéros, séparés par une virgule. */
    val biens: Map<NatureBien, String> = emptyMap(),
) {
    fun avecBien(nature: NatureBien, retenu: Boolean): SaisieArrivee = copy(biens = if (retenu) biens + (nature to "") else biens - nature)

    /**
     * Ce qui part : les réponses aux questions posées, et rien de ce qu'une autre réponse a masqué. `avecSociete` : le
     * conseil seul — absente, la société ne change pas ; vide, elle s'efface.
     */
    fun envoyee(questions: QuestionsDArrivee, avecSociete: Boolean): ArriveeSaisie {
        val achete = questions.achat && achat == true
        val arrive = questions.emmenage && emmenage == true
        val bien = questions.concerneUnBien(emmenage, achat)
        return ArriveeSaisie(
            emmenage = emmenage.takeIf { questions.emmenage },
            achat = achat.takeIf { questions.achat },
            dateArrivee = date.takeIf { bien },
            ancienCoproprietaire = ancien.nulSiVide().takeIf { achete },
            achatAPlusieurs = aPlusieurs.takeIf { achete },
            nomInterphone = interphone.nulSiVide().takeIf { arrive },
            biens = if (bien) biensSaisis() else emptyList(),
            societe = enSociete.takeIf { questions.achat && avecSociete }?.let { if (it) societe.trim() else "" },
        )
    }

    /** Plusieurs numéros dans un champ : autant de biens. */
    private fun biensSaisis(): List<BienSaisi> = NATURES.filter { it in biens }.flatMap { nature ->
        val numeros = biens.getValue(nature).split(',').mapNotNull { it.nulSiVide() }
        numeros.ifEmpty { listOf(null) }.map { BienSaisi(nature, it) }
    }.take(BIENS_MAX)

    companion object {
        /** La saisie, reprise de ce qui a déjà été répondu. */
        fun de(lue: ArriveeDeclaree) = SaisieArrivee(
            emmenage = lue.emmenage, achat = lue.achat, date = lue.date, ancien = lue.ancien.orEmpty(), aPlusieurs = lue.aPlusieurs,
            interphone = lue.interphone.orEmpty(), enSociete = if (lue.societe?.nulSiVide() != null) true else null, societe = lue.societe.orEmpty(),
            biens = NATURES.associateWith { nature -> lue.biens.filter { NatureBien.decode(it.nature) == nature } }
                .filterValues { it.isNotEmpty() }
                .mapValues { (_, declares) -> declares.mapNotNull { it.numero?.nulSiVide() }.joinToString(", ") },
        )

        /** Ce que le serveur accepte (`maxItems` et `maxLength` d'`ArriveeSaisie` et de `BienSaisi`) ; la société, à la limite du site. */
        const val BIENS_MAX = 10
        const val NUMERO_MAX = 20
        const val NOM_MAX = 120
        const val SOCIETE_MAX = 255
    }
}
