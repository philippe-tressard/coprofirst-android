// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.onglets

import fr.coprofirst.app.navigation.OngletsDuSite

/**
 * Les descriptifs d'onglets RELUS (#418, comme `DescriptifsRelus` de l'iOS, coprofirst-ios#402) :
 * le SEUL endroit qui dit lesquels l'app tait, et pourquoi. Les descriptifs se génèrent depuis
 * le site (`OngletsDuSite.descriptifs`) ; quand l'écran fait moins que le site, le texte promet
 * un geste absent. Chaque onglet que l'app porte et dont le site sert un descriptif est ici
 * **tu** (sa raison) ou **gardé** (l'empreinte du texte relu contre l'écran : sha256, 8 premiers
 * chiffres, celles de l'iOS). Tout écran qui affiche un descriptif passe par [affiche].
 *
 * Le juge, `scripts/test_descriptifs.py`, refuse un onglet porté non classé, un texte gardé que
 * le site a changé, une ligne qui ne sert plus et une lecture de la table brute ailleurs.
 *
 * La Communauté affiche les descriptifs de ses quatre onglets, gardés ci-dessous, comme l'iOS
 * depuis coprofirst-ios#480 (#420) : relus, ils ne promettent rien que l'écran n'offre.
 */
object DescriptifsRelus {
    /** « page.onglet » → la raison de le taire : le geste que le texte promet reste au site. */
    val tus: Map<String, String> = mapOf(
        "mon-lot.badges" to "décrit la page web (« bouton … en haut à droite », un lien de la FAQ)",
        "mon-lot.telecommandes" to "décrit la page web (« bouton … en haut à droite », un lien de la FAQ)",
        "espace-cs.reporting" to "promet l'export ; l'onglet dit sous la liste ce qui reste au site",
        "espace-cs.badges" to "« à tenir à jour et à exporter » ; l'app n'en est que la consultation",
        "espace-cs.materiel" to "promet le QR code de l'étiquette, qui s'ouvre dans le navigateur (hors de #814)",
        "espace-cs.baux" to "promet la correction des accès du locataire, qui reste au site (#656)",
        "espace-cs.annonces-hall" to "promet le PDF à la charte, qui reste au site ; l'onglet le dit",
        "admin.utilisateurs" to "promet la modification d'un compte, qui reste au site ; l'onglet le dit",
        "admin.maintenance" to "promet la garde des données (lancer, vérifier, exporter), qui reste au site ; l'onglet le dit",
    )

    /** « page.onglet » → l'empreinte du texte relu contre l'écran : il ne promet rien que l'écran n'offre. */
    val gardes = mapOf(
        "mon-lot.lots" to "64afc6d9",
        "mon-lot.location" to "1212e8fd",
        "mon-lot.fiche" to "3e2e49e3",
        "espace-cs.validations" to "3da87d9a",
        "espace-cs.annuaire" to "7ebef4c5",
        "espace-cs.courriels" to "9b5e203a",
        "espace-cs.fiches" to "5ada45b9",
        "espace-cs.plan-lots" to "dc8ccd73",
        "admin.a_traiter" to "4166b969",
        "admin.telemetry" to "d6000b57",
        "prestataires.prestataires" to "a040ec49",
        "prestataires.contrats" to "08cae7de",
        "prestataires.consommations" to "c56884db",
        "communaute.sondages" to "94c1c1d9",
        "communaute.idees" to "91ffc129",
        "communaute.annonces" to "64d053fb",
        "communaute.avis" to "7e5df8e5",
    )

    /** Le descriptif que l'app affiche pour l'onglet `onglet` de la page `page` ; `null` s'il est tu ou absent. */
    fun affiche(page: String, onglet: String): String? =
        OngletsDuSite.descriptifs[page]?.get(onglet)?.takeIf { "$page.$onglet" !in tus }
}
