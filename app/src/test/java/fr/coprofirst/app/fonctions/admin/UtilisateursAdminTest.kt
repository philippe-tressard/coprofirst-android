// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

import fr.coprofirst.api.modeles.GestesRoles
import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** « Utilisateurs », comme l'iOS (`AdminTests`) : la liste, ses filtres, la fiche et ses gestes, par leurs routes. */
class UtilisateursAdminTest {
    private fun compte(id: Int, prenom: String, nom: String, vararg roles: String, actif: Boolean = true, statut: String = "locataire") =
        UtilisateurAdmin(id, prenom, nom, "${prenom.lowercase()}@exemple.test", statut, roles.toList(), actif, emailVerifie = true)

    @Test
    fun laListeFiltreEtTrieCommeLeSite() {
        val comptes = listOf(
            compte(1, "Zoé", "Été", "résident"),
            compte(2, "Alix", "", "résident"),
            compte(3, "Camille", "exemple", "conseil_syndical", statut = "copropriétaire_résident"),
            compte(4, "Bea", "Etienne", "résident", actif = false),
        )
        assertEquals("par nom sans accents ni casse ; sans nom en dernier", listOf(1, 4, 3, 2), ListeUtilisateurs.affiches(comptes, "", null, FiltreCompte.Tous).map { it.id })
        assertEquals(listOf(4), ListeUtilisateurs.affiches(comptes, "", null, FiltreCompte.EnAttente).map { it.id })
        assertEquals(listOf(3), ListeUtilisateurs.affiches(comptes, "", "copropriétaire_résident", FiltreCompte.Actifs).map { it.id })
        assertEquals("tous les mots, sans accents", listOf(1), ListeUtilisateurs.affiches(comptes, "zoe ete", null, FiltreCompte.Tous).map { it.id })
        assertEquals(1, ListeUtilisateurs.membresDuConseil(comptes))
    }

    @Test
    fun laConfirmationDitVotreCompteEtCeQuOnPerd() {
        val camille = compte(11, "Camille", "Exemple", "admin")
        val retirerAdmin = GesteDeRole("admin", GesteRole.Retirer)
        assertEquals(ConfirmationRole(false, ConfirmationRole.Suite.Notifie), ConfirmationRole.de(retirerAdmin, camille, lecteur = 99))
        assertEquals(ConfirmationRole(false, ConfirmationRole.Suite.Notifie), ConfirmationRole.de(retirerAdmin, camille, lecteur = null))
        assertEquals(ConfirmationRole(true, ConfirmationRole.Suite.PerdraLAdministration), ConfirmationRole.de(retirerAdmin, camille, 11))
        val aussiOperateur = camille.copy(roles = listOf("admin", "operateur"))
        assertEquals(ConfirmationRole.Suite.GarderaLaSupervision, ConfirmationRole.de(retirerAdmin, aussiOperateur, 11).suite)
        assertNull(ConfirmationRole.de(GesteDeRole("conseil_syndical", GesteRole.Retirer), camille, 11).suite)
    }

    @Test
    fun lExploitantSeDitSansGesteServi() {
        val operateur = compte(15, "Sacha", "Plateforme", "operateur", statut = "admin_technique")
        assertTrue(operateur.operateurDesigneParLExploitant(instanceCommune = true))
        assertFalse(operateur.operateurDesigneParLExploitant(instanceCommune = false))
        assertFalse(operateur.copy(gestesRoles = listOf(GesteDeRole("operateur", GesteRole.Retirer))).operateurDesigneParLExploitant(true))
        assertFalse(operateur.copy(actif = false).operateurDesigneParLExploitant(true))
    }

    @Test
    fun lesTextesDesGestesDeRole() {
        assertEquals("+ CS", TextesRoles.bouton(GesteDeRole("conseil_syndical", GesteRole.Ajouter)))
        assertTrue(TextesRoles.bouton(GesteDeRole("admin", GesteRole.Retirer)).startsWith("– "))
        val tc = EtiquetteCompte.toutes.first { it.cle == "tc" }
        assertEquals("un état absent se lit « manque »", tc.manque, tc.texte(null))
        assertEquals(tc.sansObjet, tc.texte("sans_objet"))
    }

    @Test
    fun lesGestesChangentLaListeCommeLeServeur() = runTest {
        val service = ServiceSimule()
        val etat = EtatUtilisateurs(service) { 11 }
        etat.charger()
        assertEquals(Lecteur(11, instanceCommune = true), etat.lecteur)
        val dominique = etat.compte(12)!!

        assertEquals(AnnonceCommunaute.BanniUnMois, etat.basculerCommunaute(dominique))
        assertTrue(etat.compte(12)!!.ban.banni)
        assertEquals(AnnonceCommunaute.Reautorise, etat.basculerCommunaute(etat.compte(12)!!))

        val lectures = service.lectures
        etat.changerRole(dominique, GesteDeRole("conseil_syndical", GesteRole.Ajouter))
        assertEquals("un geste de rôle relit la liste", lectures + 1, service.lectures)
        assertEquals(listOf(12 to GesteDeRole("conseil_syndical", GesteRole.Ajouter)), service.roles)

        etat.supprimer(dominique)
        assertNull(etat.compte(12))
        assertNull("le geste fini, la fiche se retouche", etat.enCours)

        service.refus = ErreurService.Refus("Utilisateur introuvable", 404)
        val erreur = runCatching { etat.supprimer(etat.compte(11)!!) }.exceptionOrNull()
        assertEquals(service.refus, erreur)
        assertEquals("un refus ne retire rien", 1, etat.comptes!!.size)
    }

    @Test
    fun uneDemandeTraiteeQuitteLaFile() = runTest {
        val service = object : ServiceAdmin by ServiceAbsent {
            var refus: ErreurService? = null
            override suspend fun demandesProfil() = listOf(DemandeProfil(41, "Sacha EXEMPLE"), DemandeProfil(42, "Morgan FICTIF"))
            override suspend fun traiterDemandeProfil(id: Int, approuver: Boolean, motif: String?): PhraseAvis {
                refus?.let { throw it }
                return PhraseAvis(if (approuver) "Demande approuvée." else "Demande rejetée.")
            }
        }
        val etat = EtatDemandesProfil(service)
        etat.charger()
        assertEquals(PhraseAvis("Demande approuvée."), etat.traiter(etat.demandes!!.first(), approuver = true))
        assertEquals(listOf(42), etat.demandes!!.map { it.id })
        service.refus = ErreurService.Refus("Cette demande a déjà été traitée.", 409)
        assertEquals(service.refus, runCatching { etat.traiter(etat.demandes!!.first(), approuver = false, motif = "x") }.exceptionOrNull())
        assertEquals("un refus ne retire rien", listOf(42), etat.demandes!!.map { it.id })
        assertNull(etat.enCours)
    }

    private class ServiceSimule : ServiceAdmin by ServiceAbsent {
        var lectures = 0
        val roles = mutableListOf<Pair<Int, GesteDeRole>>()
        var refus: ErreurService? = null
        private var comptes = listOf(
            UtilisateurAdmin(11, "Camille", "Exemple", "camille@exemple.test", "copropriétaire_résident", listOf("admin"), true, true),
            UtilisateurAdmin(12, "Dominique", "Fictif", "dominique@exemple.test", "locataire", listOf("résident"), true, true),
        )

        override suspend fun utilisateurs(): List<UtilisateurAdmin> {
            lectures++
            return comptes
        }

        override suspend fun instanceCommune() = true

        override suspend fun changerRole(id: Int, geste: GesteDeRole, motDePasse: String?) {
            roles += id to geste
        }

        override suspend fun bannirCommunaute(id: Int, interdit: Boolean) = BanCommunaute(interdit = false, banni = interdit)

        override suspend fun relancerRapprochement(id: Int) = PhraseAvis("Aucun lot trouvé.", TonAvis.Avertissement)

        override suspend fun supprimerUtilisateur(id: Int) {
            refus?.let { throw it }
            comptes = comptes.filterNot { it.id == id }
        }
    }
}

/** Chaque geste de la fiche part par SA route du contrat, avec son corps, par le client généré. */
class ServiceUtilisateursApiTest {
    private val serveur = MockWebServer().apply { start() }
    private val session = SessionOuverte(
        Installation("https://residence.exemple.test", "Les Glycines"),
        SessionsParHote(OkHttpClient()),
        Dispatchers.Unconfined,
    ) { _: AdresseInstallation -> serveur.url("/api").toString() }
    private val service = ServiceAdminApi(session)

    @After
    fun arreter() = serveur.close()


    /**
     * Le corps d'une requête, champ → valeur, un champ `null` et un champ absent confondus
     * (la sérialisation du client en décide, coprofirst-android#99), après sa méthode et son chemin.
     */
    private fun corps(attendue: String): Map<String, String?> {
        val r = serveur.takeRequest()
        assertEquals(attendue, "${r.method} ${r.url.encodedPath}")
        return Json.parseToJsonElement(r.body!!.utf8()).jsonObject
            .mapValues { (_, v) -> (v as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content }
            .let { lu -> mapOf("action" to lu["action"], "motif_refus" to lu["motif_refus"]) }
    }

    private fun requete() = serveur.takeRequest().let { "${it.method} ${it.url.encodedPath} ${it.body?.utf8().orEmpty()}".trim() }

    @Test
    fun laListeSeLitAvecSesGestesServis() = runTest {
        serveur.repondre(200, "[${FixturesUtilisateurs.CAMILLE}]")
        val camille = service.utilisateurs().single()
        assertEquals("GET /api/admin/utilisateurs", requete())
        assertEquals("Camille EXEMPLE", camille.nomAffiche)
        assertEquals(listOf("propriétaire", "conseil_syndical", "admin"), camille.roles)
        assertEquals(
            "dans l'ordre du site ; un rôle sans geste n'offre rien",
            listOf(GesteDeRole("conseil_syndical", GesteRole.Retirer), GesteDeRole("operateur", GesteRole.Ajouter)),
            camille.gestesRoles,
        )
        assertEquals("manque", camille.etiquettes["tc"])
        assertTrue(camille.ban.banni)
    }

    @Test
    fun chaqueGestePartParSaRoute() = runTest {
        serveur.repondre(200, FixturesUtilisateurs.USER)
        service.changerRole(11, GesteDeRole("conseil_syndical", GesteRole.Ajouter))
        assertEquals("""POST /api/admin/utilisateurs/11/ajouter-role {"role":"conseil_syndical"}""", requete())
        serveur.repondre(200, FixturesUtilisateurs.USER)
        service.changerRole(11, GesteDeRole("admin", GesteRole.Retirer))
        assertEquals("""POST /api/admin/utilisateurs/11/retirer-role {"role":"admin"}""", requete())
        serveur.repondre(200, FixturesUtilisateurs.USER)
        val ban = service.bannirCommunaute(11, interdit = true)
        assertEquals("""PATCH /api/admin/utilisateurs/11/ban-communaute {"interdit":true}""", requete())
        assertTrue(ban.banni)
        serveur.repondre(200, """{"ok": true, "auto_match": {"lots": 0}, "annonce": {"ton": "warning", "texte": "Aucun lot trouvé."}}""")
        assertEquals(PhraseAvis("Aucun lot trouvé.", TonAvis.Avertissement), service.relancerRapprochement(11))
        assertEquals("POST /api/admin/utilisateurs/11/auto-match", requete())
        serveur.repondre(204, "")
        service.supprimerUtilisateur(11)
        assertEquals("DELETE /api/admin/utilisateurs/11", requete())
    }

    /**
     * #758 : le mot de passe de qui agit part avec les rôles que le serveur nomme (`sous_preuve`), à l'ajout seulement. Un serveur
     * plus ancien ne les nomme pas : rien n'est demandé, et le corps reste celui d'avant.
     */
    @Test
    fun leMotDePasseNePartQuAvecLesRolesSousPreuve() = runTest {
        serveur.repondre(200, "[${FixturesUtilisateurs.CAMILLE}]")
        assertEquals("un serveur plus ancien ne redemande rien", emptyList<GesteDeRole>(), service.utilisateurs().single().gestesRoles.filter { it.sousPreuve })
        requete()
        serveur.repondre(200, "[${FixturesUtilisateurs.NOM_CHANGE}]")
        val gestes = service.utilisateurs().single().gestesRoles
        requete()
        assertEquals("le conseil syndical, et un rôle retiré, sans mot de passe", listOf("admin", "operateur"), gestes.filter { it.sousPreuve }.map { it.role })
        assertFalse("retirer le rôle ne redemande rien", GestesRoles(admin = GestesRoles.Admin.RETIRER, sousPreuve = listOf("admin")).servis().single().sousPreuve)

        serveur.repondre(200, FixturesUtilisateurs.USER)
        service.changerRole(11, GesteDeRole("admin", GesteRole.Ajouter))
        assertEquals("""POST /api/admin/utilisateurs/11/ajouter-role {"role":"admin"}""", requete())
        serveur.repondre(200, FixturesUtilisateurs.USER)
        service.changerRole(11, gestes.first { it.role == "admin" }, "un-secret")
        assertEquals("""POST /api/admin/utilisateurs/11/ajouter-role {"role":"admin","mot_de_passe_actuel":"un-secret"}""", requete())
        serveur.repondre(202, "{}")
        service.envoyerLeLien("camille@exemple.test")
        assertEquals("""POST /api/auth/mot-de-passe-oublie {"email":"camille@exemple.test"}""", requete())
    }

    /** #758 : le nouveau nom se confirme par ce seul champ ; sans `ancien_nom` servi, rien n'est à confirmer. */
    @Test
    fun leNouveauNomSeConfirmeSeul() = runTest {
        serveur.repondre(200, "[${FixturesUtilisateurs.CAMILLE}, ${FixturesUtilisateurs.NOM_CHANGE}]")
        assertEquals(listOf(null, "Camille FICTIF"), service.utilisateurs().map { it.ancienNom })
        requete()
        serveur.repondre(200, FixturesUtilisateurs.USER)
        service.confirmerLeNom(11)
        assertEquals("""PATCH /api/admin/utilisateurs/11 {"nom_confirme":true}""", requete())
    }

    @Test
    fun lesDemandesDeProfilSeTraitentParLeurRoute() = runTest {
        serveur.repondre(200, """[{"id": 41, "utilisateur_id": 31, "statut_demande": "en_attente", "statut_souhaite": "copropriétaire_bailleur",
               "motif": "Je mets mon appartement en location.", "cree_le": "2026-11-05T09:30:00Z",
               "utilisateur_nom": "Sacha EXEMPLE", "utilisateur_email": "sacha@exemple.test",
               "statut_actuel": "copropriétaire_résident", "batiment_actuel": "Bâtiment A"}]""")
        val demande = service.demandesProfil().single()
        assertEquals("GET /api/admin/demandes-profil", requete())
        assertEquals("copropriétaire_bailleur", demande.statutSouhaite)
        assertEquals("Bâtiment A", demande.batimentActuel)

        serveur.repondre(200, """{"statut": "approuvee", "annonce": {"ton": "success", "texte": "Demande approuvée."}}""")
        assertEquals(PhraseAvis("Demande approuvée.", TonAvis.Succes), service.traiterDemandeProfil(41, approuver = true, motif = "ignoré"))
        assertEquals(mapOf("action" to "approuver", "motif_refus" to null), corps("POST /api/admin/demandes-profil/41/traiter"))
        serveur.repondre(200, """{"statut": "rejetee", "annonce": {"ton": "success", "texte": "Demande rejetée."}}""")
        service.traiterDemandeProfil(41, approuver = false, motif = "  Bail non fourni ")
        assertEquals(mapOf("action" to "rejeter", "motif_refus" to "Bail non fourni"), corps("POST /api/admin/demandes-profil/41/traiter"))
        serveur.repondre(200, """{"statut": "rejetee", "annonce": {"ton": "success", "texte": "Demande rejetée."}}""")
        service.traiterDemandeProfil(41, approuver = false, motif = " ")
        assertEquals("un motif vide ne s'envoie pas", mapOf("action" to "rejeter", "motif_refus" to null), corps("POST /api/admin/demandes-profil/41/traiter"))
    }

    @Test
    fun lInstanceCommuneSeLitSeuleDansLaConfiguration() = runTest {
        serveur.repondre(200, """{"operateur_par_exploitant": "1", "site_nom": "Les Glycines"}""")
        assertTrue(service.instanceCommune())
        assertEquals("le compte ne se relit pas ici : la résidence l'a lu (#538)", "GET /api/config", requete())
        serveur.repondre(500, "{}")
        assertFalse("illisible, l'instance n'est pas commune", service.instanceCommune())
    }

    /** Le compte que la résidence n'a pas encore lu se relit par elle, en même temps que la configuration (#538). */
    @Test
    fun leLecteurSeLitEnMemeTempsQueLaConfiguration() = runTest(timeout = 5.seconds) {
        // Chaque lecture attend que l'autre soit partie : en série, dans un ordre ou dans l'autre, l'attente ne finit pas.
        val compteDemande = CompletableDeferred<Unit>()
        val configurationDemandee = CompletableDeferred<Unit>()
        val lent = object : ServiceAdmin by ServiceAbsent {
            override suspend fun utilisateurs() = emptyList<UtilisateurAdmin>()
            override suspend fun instanceCommune(): Boolean {
                configurationDemandee.complete(Unit)
                compteDemande.await()
                return true
            }
        }
        val etat = EtatUtilisateurs(lent) {
            compteDemande.complete(Unit)
            configurationDemandee.await()
            11
        }
        etat.charger()
        assertEquals(Lecteur(11, instanceCommune = true), etat.lecteur)
        assertEquals("illisible, il n'est titulaire d'aucun compte", Lecteur(null, instanceCommune = false),
            EtatUtilisateurs(object : ServiceAdmin by ServiceAbsent {
                override suspend fun utilisateurs() = emptyList<UtilisateurAdmin>()
                override suspend fun instanceCommune() = false
            }) { null }.apply { charger() }.lecteur)
    }
}
