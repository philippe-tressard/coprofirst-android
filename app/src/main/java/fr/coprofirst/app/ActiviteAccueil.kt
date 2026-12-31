// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.WindowInfoTracker
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.LangueAppliquee
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.ReglagesPreferences
import fr.coprofirst.app.commun.TablesCommunes
import fr.coprofirst.app.commun.chaine
import fr.coprofirst.app.commun.clavier.LocalRaccourcisClavier
import fr.coprofirst.app.commun.clavier.RaccourcisClavier
import fr.coprofirst.app.commun.pieces.PiecesLocales
import fr.coprofirst.app.entree.DemandeNavigateur
import fr.coprofirst.app.entree.FabriqueParcoursEntree
import fr.coprofirst.app.entree.LocalNavigateurDeConnexion
import fr.coprofirst.app.entree.NavigateurDeLActivite
import fr.coprofirst.app.entree.NavigationEntree
import fr.coprofirst.app.entree.ParcoursEntree
import fr.coprofirst.app.entree.vitrine.LocalVitrine
import fr.coprofirst.app.entree.vitrine.VitrineDuSite
import fr.coprofirst.app.fonctions.notifications.push.NotificationsPush
import fr.coprofirst.app.navigation.InvitationMiseAJour
import fr.coprofirst.app.navigation.LocalInvitationMiseAJour
import fr.coprofirst.app.navigation.LocalMarquesPages
import fr.coprofirst.app.navigation.LocalPosture
import fr.coprofirst.app.navigation.MarquesPages
import fr.coprofirst.app.navigation.Posture
import fr.coprofirst.app.navigation.posture
import kotlinx.coroutines.flow.map

/**
 * Point d'entrée de l'app : le parcours d'entrée (qui pose le thème de sa résidence), les
 * liens d'application qui l'ouvrent (#7) et les notifications push touchées (#280) — au
 * lancement comme app ouverte.
 */
class ActiviteAccueil : ComponentActivity() {
    /** La langue appliquée, choix du compte sinon appareil (#470, `LangueAppliquee`). */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(LangueAppliquee.envelopper(base))

    /** Le même parcours que celui de `NavigationEntree` : un par activité, gardé si elle se recrée. */
    private val parcours: ParcoursEntree by lazy { ViewModelProvider(this, FabriqueParcoursEntree)[ParcoursEntree::class.java] }

    /** La page de la résidence dans le navigateur (#698) : créé avec l'activité, que le système a pu recréer pour rendre le retour. */
    private val navigateur = NavigateurDeLActivite(this) { parcours.navigateur.rendu(it) }

    /** Les raccourcis du clavier matériel que l'écran affiché offre (#69). */
    private val raccourcis = RaccourcisClavier()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        suivreLAppareil(resources.configuration)
        // Un lancement neuf (pas une activité recréée) : rien ne reste des pièces ouvertes avant.
        if (savedInstanceState == null) PiecesLocales.effacer(applicationContext)
        // Le thème de l'appareil se lit une fois, ici, et se partage (Profil › Apparence).
        val apparence = Apparence(ReglagesPreferences(applicationContext, "appareil").chaine(TablesCommunes.CLE_THEME))
        // La vitrine relue sur coprofirst.fr (#153), dans la langue appliquée (#475) : posée ici,
        // absente des tests d'interface. Une autre langue recrée l'activité, et donc la relit.
        val vitrine = VitrineDuSite.deLApp(this, LangueDeLInterface.langue)
        // Le pli d'un pliable (#242) : sa posture suit la fenêtre ; le marque-page, l'appareil.
        val pliable = MarquesPages.appareilPliable(this)
        val postures = WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { it.posture(pliable) }
        val marques = MarquesPages.de(applicationContext)
        val miseAJour = InvitationMiseAJour.de(applicationContext)
        setContent {
            val posture by remember { postures }.collectAsStateWithLifecycle(Posture(pliable))
            CompositionLocalProvider(
                LocalVitrine provides vitrine,
                LocalPosture provides posture,
                LocalMarquesPages provides marques,
                LocalRaccourcisClavier provides raccourcis,
                LocalNavigateurDeConnexion provides navigateur,
                LocalInvitationMiseAJour provides miseAJour,
            ) {
                NavigationEntree(apparence, parcours)
            }
        }
        // Un lien suivi une fois : pas de nouveau quand l'activité se recrée.
        if (savedInstanceState == null) suivre(intent)
    }

    /** L'appareil change sans recréer l'activité (`configChanges` du manifeste, #817) : un envoi parti garde son écran. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        suivreLAppareil(newConfig)
    }

    /**
     * Ce que l'activité décide de l'appareil, à sa création et à chaque changement : portrait au téléphone, libre sur grand
     * écran — un pliable qu'on déplie en change (#69) ; les barres du système, claires ou sombres comme lui.
     */
    private fun suivreLAppareil(configuration: Configuration) {
        requestedOrientation = Orientation.voulue(configuration.smallestScreenWidthDp)
        enableEdgeToEdge()
    }

    /** Ctrl+touche que l'écran n'a pas prise (#69) : un raccourci qu'il offre. */
    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        val autres = event.metaState and (KeyEvent.META_SHIFT_MASK or KeyEvent.META_ALT_MASK or KeyEvent.META_META_MASK) != 0
        return raccourcis.declencher(keyCode, event.isCtrlPressed, autres) || super.onKeyShortcut(keyCode, event)
    }

    /** La liste des raccourcis du système (Meta + /) : ceux que l'écran affiché offre. */
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        val offerts = raccourcis.offerts().map { KeyboardShortcutInfo(getString(it.libelle), it.touche, KeyEvent.META_CTRL_ON) }
        if (offerts.isNotEmpty()) data += KeyboardShortcutGroup(getString(R.string.nom_app), offerts)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        suivre(intent)
    }

    private fun suivre(intent: Intent?) {
        intent ?: return
        // Une notification touchée : son abonnement, posé par Android (app en arrière-plan) ou par
        // `AvertissementPush`, et le lien de l'alerte une fois lue (#701). Elle ne se suit qu'une fois.
        intent.getStringExtra(NotificationsPush.CLE_ABONNEMENT)?.let { abonnement ->
            val lien = intent.getStringExtra(NotificationsPush.CLE_LIEN)
            intent.removeExtra(NotificationsPush.CLE_ABONNEMENT)
            intent.removeExtra(NotificationsPush.CLE_LIEN)
            NotificationsPush.de(applicationContext).residenceDe(abonnement)?.let { parcours.suivreNotification(it, lien) }
            return
        }
        if (intent.action != Intent.ACTION_VIEW) return
        val lien = intent.dataString ?: return
        // Le retour du navigateur porte un code (#698) : il ne reste pas dans l'intention.
        if (DemandeNavigateur.estUnRetour(lien)) intent.data = null
        parcours.suivreLien(lien)
    }
}
