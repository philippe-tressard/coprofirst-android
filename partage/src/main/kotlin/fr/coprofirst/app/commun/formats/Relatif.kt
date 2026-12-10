// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.formats

import fr.coprofirst.app.commun.LangueDeLInterface
import java.time.temporal.ChronoUnit

/**
 * Les mots d’une date relative, comme le formateur relatif de l’iOS (style `.named`) : un
 * écart d'UNE unité porte son nom (« hier », « le mois dernier » ; « yesterday », « last
 * month »), deux jours aussi en français (« avant-hier », « après-demain ») ; sinon « il y a
 * N … » ou « dans N … » (« N … ago », « in N … »). La langue est celle de l'interface
 * (`LangueDeLInterface`, #470). Seul `FormatsDuSite.relatif` s'en sert.
 */
internal object Relatif {
    private class Mots(val un: String, val plusieurs: String, val hier: String? = null, val demain: String? = null)

    private class Langue(
        val mots: Map<ChronoUnit, Mots>,
        val maintenant: String,
        val avantHier: String?,
        val apresDemain: String?,
        val passe: (String) -> String,
        val futur: (String) -> String,
    )

    private val FRANCAIS = Langue(
        mapOf(
            ChronoUnit.YEARS to Mots("an", "ans", "l’année dernière", "l’année prochaine"),
            ChronoUnit.MONTHS to Mots("mois", "mois", "le mois dernier", "le mois prochain"),
            ChronoUnit.WEEKS to Mots("semaine", "semaines", "la semaine dernière", "la semaine prochaine"),
            ChronoUnit.DAYS to Mots("jour", "jours", "hier", "demain"),
            ChronoUnit.HOURS to Mots("heure", "heures"),
            ChronoUnit.MINUTES to Mots("minute", "minutes"),
            ChronoUnit.SECONDS to Mots("seconde", "secondes"),
        ),
        maintenant = "maintenant", avantHier = "avant-hier", apresDemain = "après-demain",
        passe = { "il y a $it" }, futur = { "dans $it" },
    )

    private val ANGLAIS = Langue(
        mapOf(
            ChronoUnit.YEARS to Mots("year", "years", "last year", "next year"),
            ChronoUnit.MONTHS to Mots("month", "months", "last month", "next month"),
            ChronoUnit.WEEKS to Mots("week", "weeks", "last week", "next week"),
            ChronoUnit.DAYS to Mots("day", "days", "yesterday", "tomorrow"),
            ChronoUnit.HOURS to Mots("hour", "hours"),
            ChronoUnit.MINUTES to Mots("minute", "minutes"),
            ChronoUnit.SECONDS to Mots("second", "seconds"),
        ),
        maintenant = "now", avantHier = null, apresDemain = null,
        passe = { "$it ago" }, futur = { "in $it" },
    )

    private val langue: Langue get() = if (LangueDeLInterface.anglais) ANGLAIS else FRANCAIS

    fun maintenant(): String = langue.maintenant

    fun dire(unite: ChronoUnit, n: Long, passe: Boolean): String {
        val l = langue
        val m = l.mots.getValue(unite)
        if (n == 1L) (if (passe) m.hier else m.demain)?.let { return it }
        if (n == 2L && unite == ChronoUnit.DAYS) (if (passe) l.avantHier else l.apresDemain)?.let { return it }
        val quantite = "$n ${if (n == 1L) m.un else m.plusieurs}"
        return if (passe) l.passe(quantite) else l.futur(quantite)
    }
}
