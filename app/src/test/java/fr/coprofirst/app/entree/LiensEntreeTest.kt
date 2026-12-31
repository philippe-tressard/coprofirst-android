// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.PreuveHote
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Le parcours d'entrée suivant un lien d'application (#7) ou une notification (#280) : la sollicitation, sur les choix de l'iOS (#535 : sortis de ParcoursEntreeTest). */
@OptIn(ExperimentalCoroutinesApi::class)
class LiensEntreeTest : BancEntree() {
    /** #7 : un lien vers un hôte jamais vu ouvre la connexion à son adresse, et se confirme. */
    @Test
    fun unLienVersUnHoteJamaisVuSeConfirme() = test {
        residence("Les Glycines")
        parcours.suivreLien("https://jamais-vu.exemple.test/tickets/12#msg-3")
        advanceUntilIdle()
        assertEquals(EcranEntree.Connexion, parcours.etat.value.ecran)
        assertEquals("jamais-vu.exemple.test", parcours.etat.value.saisie)
        assertEquals("Les Glycines", parcours.etat.value.reconnue?.nom)
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals("seul GET /config est parti", 1, serveur.requestCount)
        assertEquals(PreuveHote.Declaree, parcours.etat.value.confirmation?.preuve)
        // L'affaire visée attend l'ouverture de SA résidence, puis la porte la pose (#147).
        ok()
        parcours.confirmerHote()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertEquals(Destination.Element("affaire", "12"), parcours.etat.value.lien?.destination)
        parcours.lienSuivi()
        assertNull(parcours.etat.value.lien)
    }

    /** #816 : le QR code d'une étiquette porte son ancre jusqu'à l'onglet, scanné une fois ou deux. */
    @Test
    fun lEtiquetteDUneCleViseSaFiche() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        residence("Connue")
        val fiche = Destination.Page("espace-cs", "materiel", "objet-12")
        parcours.suivreLien("https://connue.exemple.test/espace-cs/materiel#objet-12")
        advanceUntilIdle()
        assertEquals("connue.exemple.test", parcours.etat.value.saisie)
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertEquals(fiche, parcours.etat.value.lien?.destination)
        parcours.lienSuivi()
        parcours.suivreLien("https://connue.exemple.test/espace-cs/materiel#objet-12")
        assertEquals(fiche, parcours.etat.value.lien?.destination)
    }

    /** #147 : le lien d'une résidence tombe quand c'est une autre qui s'ouvre. */
    @Test
    fun leLienDUneAutreResidenceTombe() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        residence("Les Glycines")
        parcours.suivreLien("https://jamais-vu.exemple.test/tickets/12")
        advanceUntilIdle()
        residence("Connue")
        parcours.saisir("connue.exemple.test")
        advanceUntilIdle()
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertNull(parcours.etat.value.lien)
    }

    /** #7 : vers une résidence connue, la connexion habituelle ; vers celle qui est ouverte, l'écran visé seul. */
    @Test
    fun unLienVersUneResidenceConnueOuOuverte() = test {
        connues.retenir(Installation("https://connue.exemple.test", "Connue"))
        residence("Connue")
        parcours.suivreLien("https://connue.exemple.test/actualites")
        advanceUntilIdle()
        assertEquals("connue.exemple.test", parcours.etat.value.saisie)
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        ok()
        parcours.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        // « /actualites » : la page des affaires, posée par la porte à l'ouverture.
        assertEquals("https://connue.exemple.test", parcours.etat.value.lien?.adresse?.url)
        parcours.lienSuivi()
        val ouverte = parcours.etat.value
        parcours.suivreLien("http://autre.exemple.test/")
        assertSame(ouverte, parcours.etat.value)
        parcours.suivreLien("https://connue.exemple.test/tickets/4")
        advanceUntilIdle()
        assertEquals(ouverte.copy(lien = parcours.etat.value.lien), parcours.etat.value)
        assertEquals(Destination.Element("affaire", "4"), parcours.etat.value.lien?.destination)
        assertEquals("GET /config, POST /auth/login, GET /auth/me (#391)", 3, serveur.requestCount)
    }
}
