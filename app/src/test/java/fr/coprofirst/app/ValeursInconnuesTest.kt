// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.Annonce
import fr.coprofirst.api.modeles.BailOut
import fr.coprofirst.api.modeles.DemandeModifRead
import fr.coprofirst.api.modeles.DiagnosticAEcheance
import fr.coprofirst.api.modeles.EntreeCarnetLue
import fr.coprofirst.api.modeles.EtatDemandeSuppression
import fr.coprofirst.api.modeles.InfoSyndicAdmin
import fr.coprofirst.api.modeles.ReleveRenouvellements
import fr.coprofirst.api.modeles.StatutUtilisateur
import fr.coprofirst.api.modeles.UtilisateurAdminRead
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.fonctions.admin.FiltreCompte
import fr.coprofirst.app.fonctions.admin.GesteDeRole
import fr.coprofirst.app.fonctions.admin.GesteRole
import fr.coprofirst.app.fonctions.admin.ListeUtilisateurs
import fr.coprofirst.app.fonctions.admin.TextesRoles
import fr.coprofirst.app.fonctions.admin.lu
import fr.coprofirst.app.fonctions.espacecs.Renouvellements
import fr.coprofirst.app.fonctions.espacecs.SyndicCS
import fr.coprofirst.app.fonctions.espacecs.lu
import fr.coprofirst.app.fonctions.monlot.lu
import fr.coprofirst.app.fonctions.profil.EtatSuppressionCompte
import fr.coprofirst.app.fonctions.profil.demandeOuverte
import fr.coprofirst.app.fonctions.residence.Nature
import fr.coprofirst.app.fonctions.residence.lue
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.ouverts
import kotlinx.serialization.KSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Une valeur servie que l'app ne connaît pas encore — une installation plus récente l'a ajoutée
 * (#424) — n'est ni masquée, ni rangée dans une catégorie trompeuse (#446, pendant de
 * coprofirst-ios#450) : elle reste visible, et rien de faux n'est affirmé. Un test par lecture,
 * chacun par le chemin réel : la réponse JSON, le client généré, puis la lecture de l'app. Tout
 * est inventé.
 */
class ValeursInconnuesTest {
    private fun <T> lire(serialiseur: KSerializer<T>, json: String): T =
        Serializer.kotlinxSerializationJson.decodeFromString(serialiseur, json)

    /** Carnet : une origine inconnue n'est ni une affaire ni un contrat ; son lien s'ouvre sur le site. */
    @Test
    fun carnetUneOrigineInconnueNEstPasUneAffaire() {
        val entree = lire(
            EntreeCarnetLue.serializer(),
            """{"date": "2026-03-02", "libelle": "Audit", "origine": "audit_energetique", "categorie_libelle": "",
               "perimetre_libelle": "", "lien": "/tickets/29"}""",
        ).lue()
        assertEquals(Nature.Autre, Nature.duCarnet(entree.origine))
        assertNull("le lien ne s'ouvre pas comme une affaire", entree.affaire)
        assertEquals(Nature.Affaire, Nature.duCarnet("affaire"))
        assertEquals(Nature.Contrat, Nature.duCarnet("contrat"))
        assertEquals(Nature.Intervention, Nature.duCarnet("intervention"))
    }

    private fun compte(statut: String, gestes: String) = lire(
        UtilisateurAdminRead.serializer(),
        """{"id": 1, "nom": "EXEMPLE", "prenom": "Camille", "email": "camille@example.com", "statut": "$statut",
           "role": "résident", "roles": ["operateur"], "actif": true, "email_verifie": true, "onboarding_complete": true,
           "onboarding_etape": 0, "preferences_notifications": "{}", "cree_le": "2026-01-01T00:00:00Z",
           "has_lots": false, "has_tc": false, "has_vigik": false, "has_bail": false,
           "etiquettes": {"loti": "ok", "tc": "ok", "vigik": "ok", "bail": "ok"}, "gestes_roles": $gestes,
           "nom_affiche": "Camille EXEMPLE", "nom_aide_affiche": ""}""",
    ).lu()

    /** Gestes de rôles : un geste inconnu est gardé (« à voir sur le site ») et ne fait plus dire « désigné par l'exploitant ». */
    @Test
    fun rolesUnGesteInconnuNeFaitPasDireDesigneParLExploitant() {
        val sansGeste = compte("copropriétaire_résident", "{}")
        assertTrue("sans aucun geste servi : désigné", sansGeste.operateurDesigneParLExploitant(true))
        val inconnu = compte("copropriétaire_résident", """{"operateur": "suspendre", "admin": "ajouter"}""")
        assertEquals(listOf(GesteDeRole("admin", GesteRole.Ajouter)), inconnu.gestesRoles)
        assertEquals(listOf("operateur"), inconnu.gestesInconnus)
        assertFalse("un geste inconnu est un geste", inconnu.operateurDesigneParLExploitant(true))
        assertTrue(TextesRoles.gesteInconnu("operateur").endsWith(" : ${ReplisServis.VALEUR}"))
    }

    private fun syndic(source: String) = lire(
        InfoSyndicAdmin.serializer(),
        """{"nom_syndic": "Cabinet Exemple", "nom_syndic_source": "$source", "adresse": "", "membres": []}""",
    ).lu()

    /** Annuaire CS : une source inconnue du nom du syndic n'est pas une saisie — le champ reste fermé. */
    @Test
    fun annuaireUneSourceInconnueNEstPasUneSaisie() {
        assertTrue(syndic("saisie").nomSaisissable)
        assertTrue(syndic("aucune").nomSaisissable)
        assertFalse(syndic("contrat").nomSaisissable)
        val inconnue = syndic("import_syndic")
        assertFalse(inconnue.nomSaisissable)
        assertFalse("ni « vient du contrat »", inconnue.nomDuContrat)
        assertTrue("sans source lue : une saisie", SyndicCS().nomSaisissable)
    }

    private fun diagnostic(urgence: String?) = lire(
        DiagnosticAEcheance.serializer(),
        """{"id": 1, "code": "dpe", "nom": "Essai", "texte_legislatif": "", "ordre": 1, "permanent": false,
           "prochaine_echeance": "2031-05-01"${urgence?.let { ", \"urgence_echeance\": \"$it\"" } ?: ""}}""",
    ).lu()

    /** Renouvellements : une urgence inconnue ne prend pas le bleu de `futur`. */
    @Test
    fun renouvellementsUneUrgenceInconnueNEstPasFuture() {
        assertTrue(diagnostic("futur").urgenceConnue)
        assertTrue(diagnostic("depasse").urgenceConnue)
        assertTrue(diagnostic("annee").urgenceConnue)
        assertTrue(diagnostic(null).urgenceConnue)
        assertFalse(diagnostic("imminent").urgenceConnue)
    }

    private fun releve(urgence: String?): Renouvellements {
        val contrats = listOf(true, false).flatMap { dansLAnnee -> listOf("\"2028-03-31\"", "null").map { dansLAnnee to it } }
            .mapIndexed { id, (dansLAnnee, dateFin) ->
                """{"id": $id, "copropriete_id": 1, "prestataire_id": 1, "type_equipement": "ascenseur", "libelle": "Contrat",
                   "date_debut": "2024-01-01", "actif": true, "prestataire_nom": "Prestataire", "date_fin": $dateFin,
                   "urgence_echeance": ${urgence?.let { "\"$it\"" } ?: "null"}, "echeance_dans_l_annee": $dansLAnnee}"""
            }
        return lire(
            ReleveRenouvellements.serializer(),
            """{"annee": 2026, "preavis_mois": 3, "compteurs": {"contrats_en_preavis": 0, "echeances_contrats_annee": 0,
               "audits_a_planifier": 0}, "contrats": [${contrats.joinToString()}], "diagnostics": []}""",
        ).lu()
    }

    /**
     * Renouvellements (#448, pendant de coprofirst-ios#511) : aucun contrat servi ne disparaît du
     * relevé — dans l'année ou non, avec ou sans date de fin, quelle que soit son urgence ; ce que
     * les trois listes du site ne rangent pas va dans « Autres échéances ».
     */
    @Test
    fun renouvellementsAucunContratNeDisparait() {
        for (urgence in listOf(null, "preavis", "annee", "futur", "imminent")) {
            val r = releve(urgence)
            val ranges = r.contratsDeLAnnee + r.contratsFuturs + r.contratsSansDate + r.contratsAutres
            assertEquals("urgence ${urgence ?: "absente"}", r.contrats.map { it.id }.toSet(), ranges.map { it.id }.toSet())
        }
    }

    /** Renouvellements : une urgence de contrat inconnue se dit « à voir sur le site », sans la teinte d'une autre. */
    @Test
    fun renouvellementsUneUrgenceInconnueDeContratNEstPasTeintee() {
        listOf(null, "preavis", "annee", "futur").forEach { assertTrue("$it", releve(it).contrats.all { c -> c.urgenceConnue }) }
        assertFalse(releve("imminent").contrats.any { it.urgenceConnue })
    }

    private fun droits(statut: String?) =
        DroitsOnglet.depuis(listOf("résident"), null, statut, estModerateur = false)

    /** Onglets : un statut inconnu n'ouvre pas les onglets réservés aux non-locataires ni aux non-gestionnaires. */
    @Test
    fun ongletsUnStatutInconnuNOuvrePasLesReserves() {
        val inconnu = droits(StatutUtilisateur.UNKNOWN_DEFAULT_OPEN_API.value)
        assertTrue(OngletsDuSite.ouverts("mes-demandes", inconnu).none { it.id == "kanban" })
        assertTrue(OngletsDuSite.ouverts("communaute", inconnu).none { it.id in setOf("sondages", "idees", "annonces") })
        // Rien de faux n'est affirmé : il n'est pas lu comme locataire ni comme gestionnaire.
        assertFalse(inconnu.locataire || inconnu.gestionnaire)
        // Les statuts connus, l'absent et le vide gardent leurs onglets.
        val resident = droits("copropriétaire_résident")
        assertTrue(OngletsDuSite.ouverts("mes-demandes", resident).any { it.id == "kanban" })
        assertTrue(OngletsDuSite.ouverts("communaute", resident).any { it.id == "sondages" })
        (StatutUtilisateur.entries.filter { it != StatutUtilisateur.UNKNOWN_DEFAULT_OPEN_API }.map { it.value } + listOf(null, ""))
            .forEach { assertFalse("$it est connu", droits(it).statutInconnu) }
    }

    private fun demande(etat: String) = lire(
        DemandeModifRead.serializer(),
        """{"id": 1, "utilisateur_id": 2, "statut_demande": "$etat", "cree_le": "2026-01-01T00:00:00Z"}""",
    )

    /** Profil : seule une demande approuvée ou rejetée rouvre le formulaire ; un état inconnu se dit. */
    @Test
    fun profilUnEtatInconnuNEstPasUneDemandeClose() {
        assertNull(demandeOuverte(listOf(demande("approuvee"), demande("rejetee"))))
        assertNotNull(demandeOuverte(listOf(demande("en_attente"))))
        assertNotNull("un état inconnu ne rouvre pas le formulaire", demandeOuverte(listOf(demande("rejetee"), demande("en_revue"))))
    }

    private fun bail(statut: String) = lire(
        BailOut.serializer(),
        """{"id": 1, "lot_id": 2, "bailleur_id": 3, "date_entree": "2025-09-01", "statut": "$statut",
           "cree_le": "2025-09-01T00:00:00Z", "mis_a_jour_le": "2025-09-01T00:00:00Z", "locataire_nom_affiche": "",
           "locataire_cle": "nom:"}""",
    ).lu()

    /** Bail : un statut inconnu reste avec les baux en cours (lots loués, vue par locataire). */
    @Test
    fun bailUnStatutInconnuResteEnCours() {
        assertTrue(bail("actif").enCours && bail("en_cours_sortie").enCours)
        assertFalse(bail("termine").enCours)
        assertTrue(bail("suspendu").enCours)
        assertFalse(bail("suspendu").termine)
    }

    private fun suppression(statut: String) = EtatSuppressionCompte.depuis(
        lire(
            EtatDemandeSuppression.serializer(),
            """{"consequences": [], "delai_annonce_jours": 30,
               "demande": {"id": 1, "statut": "$statut", "cree_le": "2026-01-01T00:00:00Z"}}""",
        ),
    )

    /** Suppression du compte : un statut inconnu n'est pas « aucune demande » ; il se dit, sans geste offert. */
    @Test
    fun suppressionUnStatutInconnuNEstPasAucuneDemande() {
        assertEquals(false, suppression("ouverte").demande?.inconnue)
        assertNull(suppression("traitee").demande)
        assertNull(suppression("retiree").demande)
        assertEquals(true, suppression("en_revue").demande?.inconnue)
    }

    /** Avis éphémère : un ton inconnu se dit « information », le plus neutre — décidé sans changement. */
    @Test
    fun avisUnTonInconnuResteNeutre() {
        val annonce = lire(Annonce.serializer(), """{"ton": "critique", "texte": "Compte gelé."}""")
        assertEquals(TonAvis.Info, TonAvis.depuis(annonce.ton.value))
    }

    /** Filtres : un type inconnu reste sous « Tous », n'est rangé sous aucun autre, et se dit par la phrase de repli — décidé sans changement. */
    @Test
    fun filtresUnTypeInconnuResteSousTousSansAutreFiltre() {
        val inconnu = compte("colocataire", "{}")
        assertEquals(listOf(inconnu), ListeUtilisateurs.affiches(listOf(inconnu), "", null, FiltreCompte.Tous))
        assertTrue(ListeUtilisateurs.affiches(listOf(inconnu), "", "locataire", FiltreCompte.Tous).isEmpty())
        assertEquals(ReplisServis.STATUT, Roles.statut(inconnu.statut).libelle)
    }
}
