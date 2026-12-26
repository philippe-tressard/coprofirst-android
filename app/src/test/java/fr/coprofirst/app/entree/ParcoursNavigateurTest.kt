// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import androidx.lifecycle.SavedStateHandle
import fr.coprofirst.app.commun.reponseJson
import fr.coprofirst.app.fonctions.profil.FixturesProfil
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.PreuveHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

/**
 * #698 : la connexion par la page de la résidence, dans le navigateur — les épreuves du lot E de la spec de
 * coprofirst (`connexion-app-par-navigateur.md` §10), sur un faux navigateur : ce qui part, et ce qui ne part pas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ParcoursNavigateurTest : BancEntree() {
    private val hote = "connue.exemple.test"
    private val resultat get() = parcours.etat.value

    /** La résidence reconnue, à ce contrat ; déjà ouverte une fois sur l'appareil, sauf `neuve`. */
    private fun TestScope.reconnue(contrat: VersionContrat = VersionContrat.CONNEXION_APP, neuve: Boolean = false, declaree: String = "https://$hote") {
        if (!neuve) connues.retenir(Installation("https://$hote", "Les Glycines"))
        serveur.enqueue(reponseJson(200, """{"site_nom": "Les Glycines", "version_contrat": "$contrat", "site_url": "$declaree"}"""))
        parcours.entrer()
        parcours.saisir(hote)
        advanceUntilIdle()
    }

    /** Le geste, puis la page que l'écran ouvre : ses paramètres. */
    private fun TestScope.ouvrirLaPage(moyen: MoyenNavigateur = MoyenNavigateur.Onglet): Map<String, String> {
        parcours.navigateur.seConnecter(moyen)
        advanceUntilIdle()
        val page = resultat.pageAOuvrir!!
        assertEquals(moyen, page.moyen)
        parcours.navigateur.pageOuverte()
        assertNull(resultat.pageAOuvrir)
        assertEquals("https://$hote/auth/connexion-app", page.adresse.substringBefore('#'))
        return page.adresse.substringAfter('#').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
    }

    private fun retour(etat: String?, iss: String = "https://$hote", code: String = "code-remis") =
        "https://coprofirst.fr/app/retour#code=$code&state=$etat&iss=${URLEncoder.encode(iss, "UTF-8")}"

    private fun chemins() = List(serveur.requestCount) { serveur.takeRequest() }

    @Test
    fun leRetourOuvreLaResidenceContreLeSecretDeLApp() = test {
        reconnue()
        val page = ouvrirLaPage()
        val forme = Regex("[A-Za-z0-9_-]{43}")
        assertTrue(forme.matches(page.getValue("defi")) && forme.matches(page.getValue("state")))
        assertEquals(setOf("defi", "state"), page.keys)
        assertEquals("rien n'est parti vers l'API", 1, serveur.requestCount)
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI))
        parcours.navigateur.rendu(IssueNavigateur.Retour(retour(page["state"])))
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, resultat.ecran)
        assertFalse(resultat.connexionEnCours)
        val requetes = chemins()
        assertEquals(listOf("/api/config", "/api/auth/app/session", "/api/auth/me"), requetes.map { it.url.encodedPath })
        // Le secret envoyé est celui dont la page n'a eu que le condensé (PKCE, S256).
        val envoi = Json.parseToJsonElement(requetes[1].body!!.utf8()).jsonObject.mapValues { it.value.jsonPrimitive.content }
        assertEquals("code-remis", envoi["code"])
        val condense = MessageDigest.getInstance("SHA-256").digest(envoi.getValue("code_verifier").toByteArray())
        assertEquals(page["defi"], Base64.getUrlEncoder().withoutPadding().encodeToString(condense))
        assertTrue("la demande est oubliée", etatDInstance.lire().isNullOrEmpty())
    }

    @Test
    fun dansUnCustomTabLaPageAttendUnToucherEtLeLienOuvreLaResidence() = test {
        reconnue()
        val page = ouvrirLaPage(MoyenNavigateur.Lien)
        assertEquals("lien", page["voie"])
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI))
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, resultat.ecran)
        assertEquals("coprofirst.fr n'est pas prise pour une résidence", "Les Glycines", resultat.ouverte?.nom)
    }

    /** Rien ne part pour un retour qui n'est pas celui de la demande, ou d'une autre résidence — à la lettre. */
    @Test
    fun unRetourQuiNeRepondPasNEnvoieRien() = test {
        reconnue()
        parcours.suivreLien(retour("sans-demande"))
        advanceUntilIdle()
        assertNull("sans demande : rien ne se dit", resultat.erreurConnexion)
        for (iss in listOf("https://$hote/", "https://autre.exemple.test", "https://$hote:443", "HTTPS://$hote", "")) {
            val page = ouvrirLaPage()
            parcours.suivreLien(retour(page["state"], iss = iss))
            advanceUntilIdle()
            assertSame("iss « $iss »", ErreurService.NavigateurSansRetour, resultat.erreurConnexion)
            // Et la demande est tombée : le bon retour n'ouvre plus rien.
            parcours.suivreLien(retour(page["state"]))
            advanceUntilIdle()
        }
        val page = ouvrirLaPage()
        parcours.suivreLien(retour(page["state"], code = ""))
        advanceUntilIdle()
        assertSame(ErreurService.NavigateurSansRetour, resultat.erreurConnexion)
        assertEquals("seul GET /config est parti", 1, serveur.requestCount)
        assertEquals(EcranEntree.Connexion, resultat.ecran)
    }

    /** Le lien d'une autre demande n'ouvre rien, et ne fait pas tomber celle qui attend ; une demande neuve remplace l'ancienne. */
    @Test
    fun uneSeuleDemandeALaFois() = test {
        reconnue()
        val premiere = ouvrirLaPage(MoyenNavigateur.Lien)
        val seconde = ouvrirLaPage(MoyenNavigateur.Lien)
        assertNotEquals(premiere["state"], seconde["state"])
        assertNotEquals(premiere["defi"], seconde["defi"])
        parcours.suivreLien(retour(premiere["state"]))
        advanceUntilIdle()
        assertEquals(1, serveur.requestCount)
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI))
        parcours.suivreLien(retour(seconde["state"]))
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, resultat.ecran)
    }

    @Test
    fun passeCinqMinutesLaDemandeNeVautPlus() = test {
        reconnue()
        val page = ouvrirLaPage()
        secondes += 301
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertSame(ErreurService.NavigateurSansRetour, resultat.erreurConnexion)
        assertEquals(1, serveur.requestCount)
    }

    @Test
    fun fermerLaPageNeDitRienEtOublieLaDemande() = test {
        reconnue()
        val page = ouvrirLaPage()
        parcours.navigateur.rendu(IssueNavigateur.Fermee)
        assertNull(resultat.erreurConnexion)
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertEquals(1, serveur.requestCount)
        assertEquals(EcranEntree.Connexion, resultat.ecran)
        parcours.navigateur.rendu(IssueNavigateur.Echec)
        assertSame("un navigateur qui échoue le dit", ErreurService.NavigateurSansRetour, resultat.erreurConnexion)
    }

    /** La réponse perdue : un seul envoi, la demande oubliée, et l'écran le dit. */
    @Test
    fun uneConnexionCoupeeApresLEnvoiNeRenvoieRien() = test {
        reconnue()
        val page = ouvrirLaPage()
        serveur.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertEquals(2, serveur.requestCount)
        assertSame(ErreurService.Injoignable, resultat.erreurConnexion)
        assertFalse(resultat.connexionEnCours)
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertEquals(2, serveur.requestCount)
    }

    /** Le système arrête l'app pendant que le navigateur est devant : une première connexion, rien de retenu. */
    @Test
    fun lAppArreteePendantLeParcoursAboutitAuRetour() = test {
        reconnue(neuve = true)
        parcours.navigateur.seConnecter(MoyenNavigateur.Onglet)
        advanceUntilIdle()
        parcours.confirmerHote()
        advanceUntilIdle()
        val etat = resultat.pageAOuvrir!!.adresse.substringAfter("state=")
        construire() // le même état d'instance, tout le reste neuf
        assertEquals(EcranEntree.Accueil, resultat.ecran)
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI))
        parcours.navigateur.rendu(IssueNavigateur.Retour(retour(etat)))
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, resultat.ecran)
        assertEquals("https://$hote", connues.derniere?.url)
    }

    /** Le cas courant : la dernière résidence se reconnaît au lancement, le retour arrive pendant ce temps. */
    @Test
    fun leRetourPasseAvantLaReconnaissanceDuLancement() = test {
        reconnue()
        val page = ouvrirLaPage()
        connues.retenir(Installation("https://autre.exemple.test", "Autre"))
        construire()
        serveur.enqueue(reponseJson(200, FixturesProfil.MOI))
        parcours.navigateur.rendu(IssueNavigateur.Retour(retour(page["state"])))
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, resultat.ecran)
        assertEquals("https://$hote", resultat.ouverte?.url)
        assertEquals("https://$hote", resultat.reconnue?.url)
    }

    /** La méthode S256 de la RFC 7636, sur son propre exemple (annexe B) : ce que le serveur recalcule. */
    @Test
    fun leCondenseEstCeluiDeLaRFC() = assertEquals(
        "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", DemandeNavigateur.condense("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
    )

    /** Le secret n'a qu'un lieu : l'état d'instance. Ni la page, ni l'état de l'écran, ni ce qu'un journal écrirait ne le portent. */
    @Test
    fun leSecretNeSortPasDeLEtatDInstance() = test {
        reconnue()
        parcours.navigateur.seConnecter(MoyenNavigateur.Lien)
        advanceUntilIdle()
        val secret = Json.parseToJsonElement(etatDInstance.lire()!!).jsonObject.getValue("verificateur").jsonPrimitive.content
        assertEquals(43, secret.length)
        assertFalse(secret in resultat.toString())
        assertFalse(secret in RetourNavigateur.Accepte(resultat.reconnue!!, "code-remis", secret).toString())
        // Et ce lieu est celui que le système garde, pas un fichier de l'app.
        val poignee = SavedStateHandle()
        poignee.chaine("demande").ecrire(secret)
        assertEquals(secret, poignee.get<String>("demande"))
    }

    /** La garde de l'hôte, avant d'ouvrir la page : un hôte jamais vu se confirme, et c'est ce geste-là qui reprend. */
    @Test
    fun unHoteJamaisVuSeConfirmeAvantLaPage() = test {
        reconnue(neuve = true)
        preuve = PreuveHote.Declaree
        parcours.navigateur.seConnecter(MoyenNavigateur.Lien)
        advanceUntilIdle()
        assertNull("la page attend", resultat.pageAOuvrir)
        assertEquals(SuiteConfirmation.Navigateur(MoyenNavigateur.Lien), resultat.confirmation?.suite)
        parcours.confirmerHote()
        advanceUntilIdle()
        assertEquals(MoyenNavigateur.Lien, resultat.pageAOuvrir?.moyen)
        assertNull(resultat.confirmation)
        assertEquals(1, serveur.requestCount)
    }

    @Test
    fun unContratTropAncienOuUnSecondNomNOuvreAucunePage() = test {
        reconnue(contrat = VersionContrat.PLANCHER)
        parcours.navigateur.seConnecter(MoyenNavigateur.Onglet)
        advanceUntilIdle()
        assertNull(resultat.pageAOuvrir)
        // Mise à jour depuis : relue, la porte s'ouvre.
        serveur.enqueue(reponseJson(200, """{"site_nom": "Les Glycines", "version_contrat": "${VersionContrat.CONNEXION_APP}", "site_url": "https://autre.exemple.test"}"""))
        parcours.navigateur.relireLaResidence()
        advanceUntilIdle()
        assertTrue(resultat.reconnue!!.sert(VersionContrat.CONNEXION_APP))
        parcours.navigateur.seConnecter(MoyenNavigateur.Onglet)
        advanceUntilIdle()
        assertNull("ouverte par un second nom", resultat.pageAOuvrir)
        // L'adresse déclarée se découvre, et se confirmera toujours.
        residence("Les Glycines")
        parcours.navigateur.allerA(resultat.reconnue!!.adresseDeclareeAutre!!)
        advanceUntilIdle()
        assertEquals("autre.exemple.test", resultat.saisie)
        assertEquals("autre.exemple.test", resultat.venue?.adresse?.enSaisie)
    }

    /** Une connexion par mot de passe commencée entre-temps : le retour de la page restée ouverte ne la double pas. */
    @Test
    fun uneAutreConnexionOublieLaDemande() = test {
        reconnue()
        val page = ouvrirLaPage(MoyenNavigateur.Lien)
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        val avant = serveur.requestCount
        parcours.suivreLien(retour(page["state"]))
        advanceUntilIdle()
        assertEquals(avant, serveur.requestCount)
        assertEquals(EcranEntree.Espace, resultat.ecran)
    }

    @Test
    fun seulLAdresseDeRetourEnEstUne() {
        assertTrue(DemandeNavigateur.estUnRetour("https://coprofirst.fr/app/retour"))
        for (autre in listOf(
            "http://coprofirst.fr/app/retour#code=a", "https://coprofirst.fr/app/retour/#code=a", "https://demo.coprofirst.fr/app/retour",
            "https://coprofirst.fr:8443/app/retour", "https://a@coprofirst.fr/app/retour", "https://coprofirst.fr.exemple.test/app/retour", "pas une adresse",
        )) assertFalse(autre, DemandeNavigateur.estUnRetour(autre))
        // Un paramètre répété ne vaut rien : jamais le premier ni le dernier au hasard.
        val demande = DemandeNavigateur()
        val page = demande.ouvrir(Installation("https://$hote", "Les Glycines"), MoyenNavigateur.Onglet).adresse
        val etat = page.substringAfter("state=")
        assertSame(RetourNavigateur.Refuse, demande.juger(retour(etat) + "&code=autre"))
    }
}
