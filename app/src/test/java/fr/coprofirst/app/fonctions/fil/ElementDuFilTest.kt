// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.fil

import fr.coprofirst.app.commun.MainDuDossier
import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.FluxItem
import fr.coprofirst.api.modeles.FluxResponse
import fr.coprofirst.app.charte.NatureDuFil
import fr.coprofirst.app.commun.fil.Chronologie
import fr.coprofirst.app.commun.fil.CibleDuFil
import fr.coprofirst.app.commun.fil.EcheanceDuFil
import fr.coprofirst.app.commun.fil.ElementDuFil
import fr.coprofirst.app.commun.texte.Separateur
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `ElementDuFil` lu depuis des réponses de GET /flux À LA FORME DU SCHÉMA (`FluxResponse`),
 * décodées par le client généré — comme le service les lit. Tout est inventé.
 */
class ElementDuFilTest {
    private fun lire(items: String): List<ElementDuFil> =
        Serializer.kotlinxSerializationJson.decodeFromString(FluxResponse.serializer(), """{"delai_recent_jours": 7, "items": [$items]}""")
            .items.orEmpty().map(ElementDuFil::depuis)

    private fun un(item: String) = lire(item).single()

    private fun item(type: String, id: String = "1", meta: String = "{}", extra: String = "") =
        """{"type": "$type", "id": "$id", "date": "2026-11-15T08:30:00Z", "titre": "T", "meta": $meta $extra}"""

    @Test
    fun laCleEstLeTypeEtLId() {
        val element = un(item("ticket_ouvert", "41"))
        assertEquals("ticket_ouvert:41", element.id)
        assertEquals(Instant.parse("2026-11-15T08:30:00Z"), element.date)
        // Sans id servi : la date, jamais une clé vide qui confondrait deux éléments.
        val sansId = un("""{"type": "faq", "date": "2026-11-15T08:30:00Z", "titre": "Q"}""")
        assertEquals("faq:${Instant.parse("2026-11-15T08:30:00Z").epochSecond}", sansId.id)
    }

    @Test
    fun laCibleSuitLaRegleDuSite() {
        assertEquals(CibleDuFil.Affaire(41), un(item("ticket_mis_a_jour", meta = """{"ticket_id": 41}""")).cible)
        assertEquals(CibleDuFil.Affaire(12), un(item("publication", meta = """{"ticket_id": 12.0}""")).cible)
        assertEquals(CibleDuFil.Sondage(3), un(item("sondage_clos", meta = """{"sondage_id": 3}""")).cible)
        assertEquals(
            CibleDuFil.Document(7, "pv.pdf"),
            un(item("document", meta = """{"document_id": 7, "fichier_nom": "pv.pdf"}""", extra = """, "lien": "/documents"""")).cible,
        )
        // Un document sans page sur le site : son résumé.
        assertEquals(CibleDuFil.Resume(null), un(item("document", meta = """{"document_id": 7}""")).cible)
        assertEquals(CibleDuFil.Resume("/annonces"), un(item("annonce", extra = """, "lien": "/annonces"""")).cible)
        // Un identifiant d'un autre type : rien ne s'ouvre de travers.
        assertEquals(CibleDuFil.Resume(null), un(item("ticket_ouvert", meta = """{"ticket_id": "41"}""")).cible)
    }

    @Test
    fun meConcerneEstServi() {
        assertTrue(un(item("ticket_ouvert", extra = """, "me_concerne": true""")).meConcerne)
    }

    /**
     * #423, #409 : le registre SERVI dit la rubrique « Urgent », jamais les badges ni l'état — même
     * quand ils diraient l'inverse (une affaire neuve « urgent » à laquelle une suite a répondu ; une
     * actualité urgente close).
     */
    @Test
    fun leRegistreServiDitLaRubriqueUrgent() {
        assertFalse(un(item("ticket_ouvert", extra = """, "badges": ["urgent"], "registre": "fil"""")).urgent)
        assertTrue(un(item("ticket_ouvert", extra = """, "registre": "urgent"""")).urgent)
        assertFalse(un(item("publication", meta = """{"urgente": true, "statut": "résolu"}""", extra = """, "registre": "fil"""")).urgent)
        // Épinglé : l'app n'a pas de rubrique « Épinglé » ; la carte se lit comme le fil.
        assertFalse(un(item("publication", meta = """{"urgente": true}""", extra = """, "registre": "epingle"""")).urgent)
    }

    /**
     * #647, coprofirst#3848 (arbitrage n° 96) : une affaire de catégorie Bug s'efface au fil — lu dans
     * `meta.affaire.discret`, jamais redérivé de la catégorie. Absent (API plus ancienne), d'un autre
     * type ou hors de la ligne `affaire` : la carte garde son allure, et sa gouttière celle de sa nature.
     */
    @Test
    fun uneAffaireDiscreteSEfface() {
        val bug = un(item("ticket_mis_a_jour", meta = """{"affaire": {"natures": ["activite"], "discret": true}}"""))
        assertTrue(bug.discret)
        assertEquals("le ver du site, pas la clé à molette de la nature", "bug", bug.pictogramme)
        val dossier = un(item("ticket_mis_a_jour", meta = """{"affaire": {"natures": ["activite"], "discret": false}}"""))
        assertFalse(dossier.discret)
        assertEquals("wrench", dossier.pictogramme)
        assertFalse("champ absent : API plus ancienne", un(item("ticket_ouvert", meta = """{"affaire": {"natures": ["activite"]}}""")).discret)
        assertFalse("une chaîne n'est pas un booléen", un(item("ticket_ouvert", meta = """{"affaire": {"discret": "true"}}""")).discret)
        assertFalse("hors de la ligne affaire", un(item("ticket_ouvert", meta = """{"discret": true}""")).discret)
        assertFalse("l'urgence d'un bug reste sienne : le registre ne dit pas l'effacement", un(item("ticket_ouvert", meta = """{"affaire": {"urgente": true}}""", extra = """, "registre": "urgent"""")).discret)
    }

    /**
     * #611, coprofirst#3711 (arbitrage n° 93) : le liseré rouge suit l'urgence de l'AFFAIRE
     * (`meta.affaire.urgente`), comme la liste des affaires — plus le registre, qui range la carte.
     * Le cas de contrôle du site : un dossier urgent, épinglé, qui a reçu une suite (TK-543477).
     */
    @Test
    fun leLisereSuitLUrgenceDeLAffaire() {
        val urgente = """{"affaire": {"urgente": true}}"""
        val epingle = un(item("ticket_mis_a_jour", meta = urgente, extra = """, "registre": "epingle""""))
        assertFalse("rangé à l'épinglé, pas en rubrique « Urgent »", epingle.urgent)
        assertTrue("mais l'affaire presse : le liseré", epingle.lisere)
        assertTrue("une actualité urgente a aussi le sien", un(item("publication", meta = urgente, extra = """, "registre": "urgent"""")).lisere)
        val calme = un(item("ticket_ouvert", meta = """{"affaire": {"urgente": false}}""", extra = """, "registre": "urgent""""))
        assertTrue(calme.urgent)
        assertFalse("le registre ne colore plus le bord", calme.lisere)
        assertFalse("une chaîne n'est pas un booléen", un(item("ticket_ouvert", meta = """{"affaire": {"urgente": "true"}}""")).lisere)
        assertFalse("l'urgence d'une actualité hors de sa ligne de pastilles", un(item("publication", meta = """{"urgente": true}""")).lisere)
    }

    /**
     * #409 : absent (un serveur qui se dirait 2.17.0 sans le champ), le registre prend le défaut
     * « fil » : l'app n'invente pas une urgence des badges ni de l'état, comme l'iOS.
     */
    @Test
    fun sansRegistreLaCarteResteAuFil() {
        val neuve = un(item("ticket_ouvert", extra = """, "badges": ["urgent"]"""))
        assertFalse(neuve.urgent)
        assertFalse(neuve.lisere)
        assertFalse(un(item("publication", meta = """{"urgente": true, "statut": "ouvert"}""")).urgent)
    }

    /**
     * #424 : un registre que l'app ne connaît pas encore (une installation plus récente en ajoute
     * un) ne fait pas tomber le Fil — avant, toute la réponse de GET /flux échouait au décodage.
     * Inconnu, il se lit au fil, comme l'iOS : l'app n'invente pas une urgence.
     */
    @Test
    fun unRegistreInconnuNeFaitPasTomberLeFil() {
        val inconnu = un(item("ticket_ouvert", extra = """, "badges": ["urgent"], "registre": "consigne""""))
        assertEquals(FluxItem.Registre.FIL, inconnu.registre)
        assertFalse(inconnu.urgent)
    }

    @Test
    fun lEcheanceEstServieJamaisComptee() {
        val datee = un(item("ticket_mis_a_jour", meta = AFFAIRE_DATEE)).echeance
        assertEquals(EcheanceDuFil("J-8", passee = false, debut = "2026-11-23T08:00:00Z", fin = "2026-11-25T16:00:00Z"), datee)
        val maintenant = Instant.parse("2026-11-15T10:00:00Z")
        assertEquals("lun. 23 nov.${Separateur.fleche}25 nov.", datee?.dates(maintenant))
        // Le même jour : la fin se tait ; passée, le délai perd sa teinte ; close, pas de délai.
        val passee = un(item("ticket_mis_a_jour", meta = """{"affaire": {"debut": "2026-11-12T08:00:00Z", "fin": "2026-11-12T16:00:00Z",
            "echeance": {"etat": "passee", "libelle": "Passé", "plusieurs_jours": false}}}""")).echeance
        assertEquals(EcheanceDuFil("Passé", passee = true, debut = "2026-11-12T08:00:00Z", fin = null), passee)
        assertEquals("jeu. 12 nov.", passee?.dates(maintenant))
        val close = un(item("ticket_resolu", meta = """{"affaire": {"debut": "2026-11-11T08:00:00Z", "echeance": {"etat": "close", "libelle": null}}}"""))
        assertNull(close.echeance?.libelle)
        // Sans échéance ni début (installation antérieure, affaire sans date) : rien.
        assertNull(un(item("ticket_ouvert", meta = """{"affaire": {"natures": ["activite"]}}""")).echeance)
        assertNull(un(item("ticket_ouvert", meta = """{"affaire": {"echeance": {"etat": "a_venir"}}}""")).echeance)
    }

    /**
     * coprofirst#3853 : le nombre de suites d'un dossier se lit sur sa carte repliée — servi pour ce
     * lecteur (`meta.affaire.nombre_suites`), jamais compté. Une installation qui ne le sert pas encore,
     * ou une valeur d'un autre type : 0, et la carte n'en dit rien.
     */
    @Test
    fun leNombreDeSuitesEstServiJamaisCompte() {
        fun suites(affaire: String) = un(item("ticket_mis_a_jour", meta = """{"ticket_id": 7, "affaire": $affaire}""")).meta.suites
        assertEquals(0, suites("""{"natures": ["activite"]}"""))
        assertEquals(0, suites("""{"nombre_suites": 0}"""))
        assertEquals(1, suites("""{"nombre_suites": 1}"""))
        assertEquals(12, suites("""{"nombre_suites": 12}"""))
        assertEquals("un nombre JSON flottant reste un nombre", 3, suites("""{"nombre_suites": 3.0}"""))
        assertEquals("une chaîne n'est pas un nombre", 0, suites("""{"nombre_suites": "3"}"""))
        assertEquals("hors de la ligne d'une affaire, rien", 0, un(item("ticket_ouvert", meta = """{"nombre_suites": 3}""")).meta.suites)
    }

    /** #714 : qui a la main sur un dossier du fil, servi (`meta.affaire.a_la_main`) ; non servi, ou hors d'un dossier : rien. */
    @Test
    fun quiALaMainEstServiAuFil() {
        fun main(affaire: String) = un(item("ticket_mis_a_jour", meta = """{"ticket_id": 7, "affaire": $affaire}""")).meta.main
        assertNull(main("""{"statut": "en_cours"}"""))
        assertNull(un(item("ticket_ouvert", meta = """{"a_la_main": "Syndic"}""")).meta.main)
        assertEquals(MainDuDossier("Syndic", "en_cours"), main("""{"statut": "en_cours", "a_la_main": "Syndic", "prestataires_en_main": ""}"""))
        val chezEux = main("""{"statut": "chez_prestataire", "a_la_main": "Prestataire", "prestataires_en_main": "Ascenseurs du Parc"}""")
        assertEquals("Ascenseurs du Parc", chezEux?.noms)
        assertNull("absorbé : ses noms sont ceux de sa principale", chezEux?.copy(fusionnee = true)?.noms)
        assertEquals("résolu", main("""{"statut": "publie", "suivi_actualite": "résolu", "a_la_main": "Résolu"}""")?.etat)
    }

    /** #778 : le jour de reprise d'un dossier en stand-by, servi au fil ; nul, illisible ou non servi, rien ne se montre. */
    @Test
    fun leStandByEstServiAuFil() {
        fun standBy(affaire: String) = un(item("ticket_mis_a_jour", meta = """{"ticket_id": 7, "affaire": $affaire}""")).meta.standBy
        assertEquals(LocalDate.of(2027, 1, 15), standBy("""{"stand_by_reprise": "2027-01-15"}"""))
        for (rien in listOf("""{}""", """{"stand_by_reprise": null}""", """{"stand_by_reprise": "bientôt"}""")) assertNull(rien, standBy(rien))
    }

    /**
     * #500 (coprofirst#3389, v3.150.0) : le délai arrive dans la langue de la requête (« D-8 »,
     * « Today », « In progress », « Past ») ; l'app l'affiche tel quel, et sa teinte suit l'état
     * servi (`etat`), jamais le mot.
     */
    @Test
    fun lEcheanceServieEnAnglaisSAfficheTelleQuelle() {
        fun echeance(etat: String, libelle: String) = un(
            item("ticket_mis_a_jour", meta = AFFAIRE_DATEE.replace("\"etat\": \"a_venir\", \"jours\": 8, \"libelle\": \"J-8\"", "\"etat\": \"$etat\", \"libelle\": \"$libelle\"")),
        ).echeance
        assertEquals("D-8" to false, echeance("a_venir", "D-8")?.let { it.libelle to it.passee })
        assertEquals("Today" to false, echeance("jour_j", "Today")?.let { it.libelle to it.passee })
        assertEquals("In progress" to false, echeance("en_cours", "In progress")?.let { it.libelle to it.passee })
        assertEquals("Past" to true, echeance("passee", "Past")?.let { it.libelle to it.passee })
    }

    @Test
    fun laNatureEnPastilleNeRepetePasLaRubrique() {
        val activite = un(item("ticket_mis_a_jour", meta = """{"affaire": {"natures": ["activite"]}}"""))
        assertEquals("wrench", activite.pictogramme)
        assertNull("« Dossier mis à jour » dit déjà « Dossier »", activite.natureEnPastille)
        val calendrier = un(item("ticket_mis_a_jour", meta = """{"affaire": {"natures": ["calendrier"]}}"""))
        assertEquals("Calendrier", calendrier.natureEnPastille?.libelle)
        assertEquals("badge-purple", calendrier.natureEnPastille?.badge)
        assertEquals("calendar-days", calendrier.pictogramme)
        // Une actualité datée porte deux natures : l'actualité prime, et la rubrique la dit déjà.
        val actualite = un(item("publication", meta = """{"affaire": {"natures": ["calendrier", "actualite"]}}"""))
        assertEquals("actualite", actualite.natureDeLAffaire?.code)
        assertNull(actualite.natureEnPastille)
        // Sans nature (document, annonce…) : le pictogramme de la rubrique.
        val document = un(item("document"))
        assertNull(document.natureDeLAffaire)
        assertEquals("file-text", document.pictogramme)
        // Un type inconnu : neutre, jamais une erreur.
        assertEquals(NatureDuFil.inconnue, un(item("nouveau_type")).nature)
    }

    @Test
    fun laLectureLeLieuEtLesPiecesSontServis() {
        val element = un(item("ticket_ouvert", meta = """{"affaire": {"lecture": $LECTURE_CS, "perimetre_libelle": "Bât. 2 › Toit"},
            "photos_urls": ["/uploads/tickets/1.jpg"], "fichiers_urls": ["/uploads/tickets/devis.pdf"]}"""))
        assertEquals("CS", element.meta.lecture?.court)
        assertEquals("Bât. 2 › Toit", element.meta.lieu)
        assertEquals(listOf("/uploads/tickets/1.jpg"), element.pieces.photos)
        assertEquals(listOf("/uploads/tickets/devis.pdf"), element.pieces.documents)
        // Le périmètre par défaut se tait ; une lecture illisible n'emporte pas la carte.
        val defaut = un(item("ticket_ouvert", meta = """{"affaire": {"lecture": {"court": 3}, "perimetre_libelle": ""}, "photos_urls": "x"}"""))
        assertNull(defaut.meta.lecture)
        assertNull(defaut.meta.lieu)
        assertTrue(defaut.pieces.vide)
    }

    @Test
    fun leFilSeRangeJourParJourAParis() {
        val elements = lire(
            listOf("2026-11-14T23:30:00Z", "2026-11-15T08:00:00Z", "2026-11-14T21:00:00Z", "2026-11-13T09:00:00Z")
                .mapIndexed { rang, date -> """{"type": "faq", "id": "$rang", "date": "$date", "titre": "Q"}""" }
                .joinToString(","),
        )
        val jours = Chronologie.parJour(elements)
        // 23 h 30 UTC le 14 : déjà le 15 à Paris (UTC+1).
        assertEquals(listOf("2026-11-15", "2026-11-14", "2026-11-13"), jours.map { it.jour })
        assertEquals(listOf("faq:1", "faq:0"), jours.first().elements.map { it.id })
        val maintenant = Instant.parse("2026-11-15T10:00:00Z")
        assertEquals(Chronologie.Veille.Aujourdhui, Chronologie.quand("2026-11-15", maintenant))
        assertEquals(Chronologie.Veille.Hier, Chronologie.quand("2026-11-14", maintenant))
        assertEquals(Chronologie.Veille.Avant, Chronologie.quand("2026-11-13", maintenant))
    }

    @Test
    fun uneFicheNeSOuvreQueDeclaree() {
        val sondage = setOf(DestinationDuFil.SONDAGE)
        assertEquals(DestinationDuFil.Resume, DestinationDuFil.pour(CibleDuFil.Resume(null), sondage))
        assertEquals(DestinationDuFil.Document(7, "pv.pdf"), DestinationDuFil.pour(CibleDuFil.Document(7, "pv.pdf"), sondage))
        assertEquals(DestinationDuFil.Element("sondage", 3), DestinationDuFil.pour(CibleDuFil.Sondage(3), sondage))
        // L'affaire attend la fiche de Mes affaires (#16) ; déclarée, elle s'ouvre comme le sondage.
        assertNull(DestinationDuFil.pour(CibleDuFil.Affaire(41), sondage))
        assertEquals(DestinationDuFil.Element("affaire", 41), DestinationDuFil.pour(CibleDuFil.Affaire(41), setOf("affaire")))
    }

    @Test
    fun voirSurLeSiteResteSurLaResidence() {
        val adresse = "https://residence.example.com"
        assertEquals("https://residence.example.com/annonces?id=4", DestinationDuFil.surLeSite("/annonces?id=4", adresse))
        assertEquals("https://residence.example.com/faq", DestinationDuFil.surLeSite("https://residence.example.com/faq", adresse))
        assertEquals("https://residence.example.com/sous/faq", DestinationDuFil.surLeSite("/faq", "https://residence.example.com/sous"))
        assertNull(DestinationDuFil.surLeSite("https://ailleurs.example.com/faq", adresse))
        assertNull(DestinationDuFil.surLeSite("javascript:alert(1)", adresse))
        assertNull(DestinationDuFil.surLeSite(null, adresse))
    }

    private companion object {
        const val AFFAIRE_DATEE = """{"ticket_id": 38, "affaire": {"debut": "2026-11-23T08:00:00Z", "fin": "2026-11-25T16:00:00Z",
            "echeance": {"etat": "a_venir", "jours": 8, "libelle": "J-8", "plusieurs_jours": true}, "natures": ["calendrier"]}}"""
        const val LECTURE_CS = """{"cle": "cs", "icones": ["shield-check"], "court": "CS", "long": "Conseil syndical seul",
            "titre": "Conseil syndical seul", "profils": [], "perimetre_reserve": false, "hors_perimetre": [], "du_perimetre": "",
            "phrase": "Personne d'autre que le conseil syndical ne la lit.", "exclus": "", "par_defaut": false, "avertissement": ""}"""
    }
}
