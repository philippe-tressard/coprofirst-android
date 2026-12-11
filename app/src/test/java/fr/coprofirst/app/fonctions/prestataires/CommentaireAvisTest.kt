// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.prestataires

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Le commentaire d'un avis composé et relu comme le site (`phraseGeneree`,
 * `decomposerCommentaire`, #229) — les cas de `AvisSaisiTests` de l'iOS (coprofirst-ios#260).
 */
class CommentaireAvisTest {
    @Test
    fun laPhraseSuitLOrdreDuSiteEtSaForme() {
        assertEquals("", CommentaireAvis.phrase(emptySet(), emptySet()))
        assertEquals(
            "Points forts : délai respecté, travail soigné. Points faibles : retard.",
            CommentaireAvis.phrase(setOf("travail soigné", "délai respecté"), setOf("retard")),
        )
        assertEquals("Points faibles : retard, facture contestée.", CommentaireAvis.phrase(emptySet(), setOf("facture contestée", "retard")))
    }

    @Test
    fun leCommentaireEstLaPhrasePuisLeTexteLibre() {
        assertEquals("Points forts : délai respecté.\nTrès bien.", CommentaireAvis.complet("Points forts : délai respecté.", "  Très bien. "))
        assertEquals("Très bien.", CommentaireAvis.complet("", "Très bien."))
        assertEquals("", CommentaireAvis.complet("", "   "))
    }

    @Test
    fun uneLectureRendLesCasesEtLeTexte() {
        val phrase = CommentaireAvis.phrase(setOf("délai respecté"), setOf("retard", "intervenant injoignable"))
        val lu = CommentaireAvis.decomposer(CommentaireAvis.complet(phrase, "Deux relances.\nPuis réglé."))
        assertEquals(setOf("délai respecté"), lu.forts)
        assertEquals(setOf("retard", "intervenant injoignable"), lu.faibles)
        assertEquals("Deux relances.\nPuis réglé.", lu.libre)
    }

    @Test
    fun unTexteQuiRessembleALaPhraseResteLibre() {
        val inconnu = "Points forts : ponctuel.\nSuite."
        assertEquals(CommentaireAvis.Decompose(libre = inconnu), CommentaireAvis.decomposer(inconnu))
        assertEquals(CommentaireAvis.Decompose(libre = "Très bien."), CommentaireAvis.decomposer("Très bien."))
        assertEquals(CommentaireAvis.Decompose(libre = ""), CommentaireAvis.decomposer(null))
    }

    // ── La lecture dans la langue du lecteur (`commentaireLu`, `RENDU_COMMENTAIRE`, #483) ──

    @Test
    fun enAnglaisLaPhraseSeTraduitEtLeTexteLibreReste() {
        assertEquals(
            "Strengths: on time, high-quality workmanship. Weaknesses: late.\nDeux relances.",
            CommentaireAvis.lu("Points forts : délai respecté, travail soigné. Points faibles : retard.\nDeux relances.", anglais = true),
        )
        assertEquals("Weaknesses: contractor unreachable.", CommentaireAvis.lu("Points faibles : intervenant injoignable.", anglais = true))
    }

    @Test
    fun enAnglaisLOrdreEnregistreEtLesEspacesDuTexteLibreRestent() {
        // L'ordre de la phrase est celui de l'enregistrement, pas celui de la table (le site :
        // `phraseGeneree(forts, faibles, t)` sur les motifs décomposés) ; la suite, à l'octet.
        assertEquals(
            "Strengths: high-quality workmanship, on time.\n  Très bien.  \n",
            CommentaireAvis.lu("Points forts : travail soigné, délai respecté.  \n  Très bien.  \n", anglais = true),
        )
    }

    @Test
    fun unTexteQuiRessembleALaPhraseNeSeTraduitPas() {
        listOf("Points forts : ponctuel.\nSuite.", "Très bien.", "Points forts : délai respecté", "").forEach {
            assertEquals(it, CommentaireAvis.lu(it, anglais = true))
        }
        assertEquals("", CommentaireAvis.lu(null, anglais = true))
    }

    @Test
    fun enFrancaisLeCommentaireEstRenduALOctet() {
        listOf(
            "Points forts : travail soigné, délai respecté.  \nSuite ",
            "Points forts : délai respecté. Points faibles : retard.",
        ).forEach { assertEquals(it, CommentaireAvis.lu(it, anglais = false)) }
    }

    @Test
    fun uneTableSansLaRegleGardeLAffichageEnregistre() {
        // Une table d'avant la règle (`rendu` absent : `renduAnglais` vide) : en anglais comme en
        // français, l'affichage d'aujourd'hui, octet pour octet.
        listOf(
            "Points forts : délai respecté.\nSuite.",
            "Points forts : travail soigné, délai respecté.  \n  Très bien.  \n",
            "Points forts : délai respecté, travail soigné. Points faibles : retard.",
            "Points faibles : retard, bruit.\nÀ revoir.",
            "Très bien.",
            "",
        ).forEach { enregistre ->
            listOf(true, false).forEach { anglais ->
                assertEquals(enregistre, CommentaireAvis.lu(enregistre, anglais = anglais, rendu = emptyMap()))
            }
        }
    }

    @Test
    fun laTableGenereeCouvreChaquePieceDeLaPhrase() {
        // `lu` lit la table par getValue : chaque préfixe et chaque motif y a son entrée.
        val pieces = listOf(TablesNotations.PREFIXE_FORTS, TablesNotations.PREFIXE_FAIBLES) +
            TablesNotations.pointsForts + TablesNotations.pointsFaibles
        assertEquals(pieces.toSet(), TablesNotations.renduAnglais.keys)
    }
}
