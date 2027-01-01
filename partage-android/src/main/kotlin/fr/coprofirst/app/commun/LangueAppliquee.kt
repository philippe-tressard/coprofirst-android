// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration

/**
 * La langue appliquée à l'interface (#470, chantier bilingue coprofirst#3291), comme l'iOS
 * (`Langue.effective`) : le CHOIX du compte de la résidence ouverte (`langue` de GET /auth/me,
 * réglé au Profil), sinon la langue de l'appareil, sinon le français.
 *
 * - La langue de l'appareil est la première de ses langues que l'app sait parler (`fr`, `en`) —
 *   sous Android 13, le réglage « Langue de l'app » du système compte : il fait la
 *   configuration de base. Une autre langue (allemand seul…) : le français.
 * - Le choix du compte se GARDE sur l'appareil (préférences `appareil`, exclues de la
 *   sauvegarde) : l'app s'ouvre dans la langue du compte avant même de relire son profil.
 * - Chaque contexte qui affiche se fait [envelopper] (`attachBaseContext`) : les ressources
 *   suivent la langue appliquée, que `values-en` ne fasse jamais parler anglais à qui a choisi
 *   le français. L'envelopper pose aussi [LangueDeLInterface] (formats, `selon`).
 * - La montre n'a pas de Profil : elle suit l'appareil (`choix = null`), comme l'Apple Watch.
 */
object LangueAppliquee {
    private const val FICHIER = "appareil"
    private const val CLE = "langue_du_compte"
    private val PARLEES = LangueDeLInterface.LANGUES.toSet()

    /** La première langue de l'appareil que l'app parle ; le français sinon. */
    fun deLAppareil(configuration: Configuration): String {
        val langues = configuration.locales
        return (0 until langues.size()).map { langues[it].language }.firstOrNull { it in PARLEES }
            ?: LangueDeLInterface.FRANCAIS
    }

    /** Le choix du compte s'il est une langue parlée ; `null` (« Automatique », #479) sinon. */
    fun choixParle(choix: String?): String? = choix?.takeIf { it in PARLEES }

    /** Le choix du compte s'il est une langue parlée ; la langue de l'appareil sinon. */
    fun effective(choix: String?, appareil: String): String = choixParle(choix) ?: appareil

    /** Le choix gardé du dernier compte lu ; `null` : il suit l'appareil. */
    fun choixGarde(contexte: Context): String? = preferences(contexte).getString(CLE, null)

    /**
     * Garde le choix lu du compte (`null` ou « » : l'appareil). Rend `true` si la langue
     * appliquée change — l'activité se recrée alors, la seule façon de relire les ressources.
     */
    fun garder(contexte: Context, choix: String?): Boolean {
        val propre = choixParle(choix)
        if (propre == choixGarde(contexte)) return false
        preferences(contexte).edit().apply { if (propre == null) remove(CLE) else putString(CLE, propre) }.apply()
        // La configuration de l'application, jamais celle d'un contexte enveloppé (déjà forcée).
        val appareil = deLAppareil(contexte.applicationContext.resources.configuration)
        return effective(propre, appareil) != LangueDeLInterface.langue
    }

    /** L'appareil, tel que `configuration` le dit, change-t-il la langue que `affiche`, enveloppé, montre ? */
    fun change(affiche: Context, configuration: Configuration): Boolean =
        effective(choixGarde(affiche), deLAppareil(configuration)) != affiche.resources.configuration.locales[0].language

    /**
     * Le contexte de `base` dans la langue appliquée ; [LangueDeLInterface] la suit. Le lint de
     * ce module ne voit pas le bundle des apps : chacune y désactive le découpage par langue
     * (`bundle.language.enableSplit = false`), que le lint de l'app vérifie.
     */
    @SuppressLint("AppBundleLocaleChanges")
    fun envelopper(base: Context, choix: String? = choixGarde(base)): Context {
        LangueDeLInterface.langue = effective(choix, deLAppareil(base.resources.configuration))
        // La langue SEULE : le reste (taille du texte, thème, fenêtre) suit l'appareil, sans recréer l'activité (#817).
        // `fontScale` à 0 : « non dit ». Une configuration neuve peut le porter à 1, qui figerait la taille du texte.
        val configuration = Configuration().apply {
            fontScale = 0f
            setLocale(LangueDeLInterface.locale)
        }
        return base.createConfigurationContext(configuration)
    }

    private fun preferences(contexte: Context) = contexte.getSharedPreferences(FICHIER, Context.MODE_PRIVATE)
}
