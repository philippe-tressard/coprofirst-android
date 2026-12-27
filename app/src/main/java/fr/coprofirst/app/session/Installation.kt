// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.session

import fr.coprofirst.app.navigation.OrdrePages
import fr.coprofirst.app.navigation.PageDeNavigation
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.navigation.SurchargePage
import kotlinx.serialization.Serializable

/**
 * Une installation de CoproFirst : une résidence, à son adresse. Ne garde que ce que
 * GET /config sert publiquement — rien qui dise qui est l'utilisateur.
 */
@Serializable
data class Installation(
    /** `https://<hôte>`, déjà normalisée (`AdresseInstallation`). */
    val url: String,
    /** Le nom de la résidence (`site_nom`). */
    val nom: String,
    /** Le contrat servi (`version_contrat`), tel que servi ; absent s'il ne l'est pas. */
    val versionContrat: String? = null,
    /**
     * La version du logiciel servi (`version_logicielle`), telle que servie ; absente s'il ne la
     * sert pas. Elle ne compte que pour une nouveauté hors du contrat (#485 : un fichier du site).
     */
    val versionLogicielle: String? = null,
    /** Le code de sa palette (`site_palette`) ; absent : la charte. */
    val codePalette: String? = null,
    /** L'ordre de la barre réglé par l'administration (`pages_order`) ; absent : l'ordre du site. */
    val ordrePages: List<String>? = null,
    /** Ce que l'administration a écrit pour chaque page (`page_config_<id>`). */
    val surchargesPages: Map<String, SurchargePage> = emptyMap(),
    /** Elle a téléversé un logo (`site_logo` servi) ; sinon, celui de CoproFirst (#137). */
    val aUnLogo: Boolean = false,
    /** Et sa variante pour le fond sombre (`site_logo_sombre`). */
    val aUnLogoSombre: Boolean = false,
    /**
     * Suspendue (`installation_suspendue`, Registre R6, contrat 2.5.0) : consultation seule. Servie
     * en CHAÎNE, « 1 » ou « 0 » ; toute autre valeur, ou son absence : non suspendue.
     */
    val suspendue: Boolean = false,
    /** L'adresse que le serveur donne pour la sienne (`site_url`) ; elle diffère quand on l'ouvre par un autre nom. */
    val adresseDeclaree: String? = null,
) {
    val adresse: AdresseInstallation? get() = AdresseInstallation.relire(url)

    /**
     * Son adresse déclarée, si ce n'est pas celle-ci (#698) : ses passkeys ne valent que là. Une adresse
     * absente ou qui n'en est pas une (un serveur de secours sert `https://localhost`) ne dit rien.
     */
    val adresseDeclareeAutre: AdresseInstallation? get() = adresseDeclaree?.let(AdresseInstallation::normaliser)?.takeIf { it != adresse }
    val contrat: VersionContrat? get() = VersionContrat.lire(versionContrat)

    /** Sert-elle ce contrat (une porte au-dessus du plancher) ? Un contrat illisible : non. */
    fun sert(version: VersionContrat): Boolean = contrat?.let { it >= version } ?: false

    /**
     * Sert-elle ce logiciel ? La porte d'une nouveauté que le contrat ne date pas — le manuel
     * anglais (#485) est un fichier du site, et v3.146.0 comme v3.147.0 servent le contrat 3.4.0.
     * Trois nombres, comme le contrat ([VersionContrat.lire]). Une version illisible : non.
     */
    fun sertLeLogiciel(version: VersionContrat): Boolean = VersionContrat.lire(versionLogicielle)?.let { it >= version } ?: false

    /**
     * Dit-elle servir le plancher ? Ce qu'il porte s'offre alors sans porte : la modération —
     * signaler, masquer (coprofirst#2861) — et le relais des push (coprofirst#2789), au plancher
     * depuis v3.121.2 (#311). Une installation plus ancienne ne s'ouvre pas (`depuisConfig`) ;
     * un contrat absent ou illisible n'ouvre rien, comme l'iOS (`sert(.plancher)`).
     */
    val sertLePlancher: Boolean get() = sert(VersionContrat.PLANCHER)

    /**
     * Ce contrat est sous le plancher : `depuisConfig` le refuse, il ne vient donc que de la dernière ouverture, d'avant
     * cette version de l'app (#724). GET /config se relit (`Decouverte.relire`) avant d'en conclure quoi que ce soit.
     */
    val sousLePlancher: Boolean get() = contrat?.let { it < VersionContrat.PLANCHER } ?: false

    /** Offre-t-elle les passkeys (#638, #707) ? Jamais la démonstration, où le serveur ne les offre pas. */
    val offreLesPasskeys: Boolean get() = sertLePlancher && adresse != AdresseInstallation.DEMO

    /** La barre de cette résidence : ses pages, dans son ordre, avec ses libellés. */
    val pages: List<PageDeNavigation>
        get() = OrdrePages.ordonner(PagesParDefaut.toutes, ordrePages, surchargesPages)

    companion object {
        private const val PREFIXE_PAGE = "page_config_"

        /**
         * L'installation que décrit GET /config.
         * @throws ErreurService.PasCoproFirst si rien n'y nomme une résidence ;
         * @throws ErreurService.ResidenceAMettreAJour si elle sert un contrat plus
         *   ancien que le plancher : ses réponses ne se décoderaient pas. Une version
         *   absente ou illisible ne bloque pas.
         */
        fun depuisConfig(adresse: AdresseInstallation, cles: Map<String, String?>): Installation {
            val nom = cles["site_nom"]?.trim().orEmpty()
            if (nom.isEmpty()) throw ErreurService.PasCoproFirst
            val surcharges = cles.entries
                .filter { it.key.startsWith(PREFIXE_PAGE) }
                .mapNotNull { (cle, json) -> SurchargePage.lire(json)?.let { cle.removePrefix(PREFIXE_PAGE) to it } }
                .toMap()
            val installation = Installation(
                url = adresse.url,
                nom = nom,
                versionContrat = cles["version_contrat"],
                versionLogicielle = cles["version_logicielle"],
                codePalette = cles["site_palette"]?.takeIf { it.isNotBlank() },
                ordrePages = OrdrePages.lire(cles["pages_order"]),
                surchargesPages = surcharges,
                aUnLogo = !cles["site_logo"].isNullOrBlank(),
                aUnLogoSombre = !cles["site_logo_sombre"].isNullOrBlank(),
                suspendue = cles["installation_suspendue"]?.trim() == "1",
                adresseDeclaree = cles["site_url"]?.takeIf { it.isNotBlank() },
            )
            if (installation.sousLePlancher) throw ErreurService.ResidenceAMettreAJour
            return installation
        }
    }
}
