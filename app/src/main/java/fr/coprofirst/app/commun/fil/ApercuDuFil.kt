// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.fil

import fr.coprofirst.api.modeles.FluxItem
import fr.coprofirst.app.commun.LangueDeLInterface
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.Instant
import java.time.ZoneId

/**
 * Le fil inventé qu'on montre HORS de toute résidence : l'illustration d'« En savoir plus »
 * (#153), comme l'iOS (`Apercu.fil`, ses trois premiers éléments) — une urgence, une
 * actualité datée, une affaire du jour avec qui la lit et son lieu. Rien n'y vient d'une
 * personne ni d'une adresse réelle ; aucune image du site (les captures portent le logo).
 *
 * `meta` est écrit à la forme que sert coprofirst (`meta.affaire`, `flux/commun`) et relu
 * par `MetaDuFil.lire`, comme un vrai élément du fil : l'aperçu ne peut pas dériver de la carte.
 *
 * Dans la langue de l'interface (#475), comme la vitrine qu'il illustre : l'anglais de ce que le
 * serveur sert (échéance, pastille de lecture) est celui de coprofirst v3.150.3
 * (`messages_api.json` : « D-{jours} », « Today », `lectures`), le reste un contenu inventé.
 *
 * Divergence déclarée (d'étape) : l'iOS n'a pas encore son aperçu en anglais (coprofirst-ios#592).
 */
object ApercuDuFil {
    fun elements(maintenant: Instant = Instant.now(), anglais: Boolean = LangueDeLInterface.anglais): List<ElementDuFil> {
        val t = if (anglais) ANGLAIS else FRANCAIS
        val aujourdhui = maintenant.atZone(PARIS).toLocalDate()
        fun le(jours: Long, heure: Int): Instant = aujourdhui.plusDays(jours).atTime(heure, 0).atZone(PARIS).toInstant()
        fun element(
            id: Int, type: String, date: Instant, titre: String, detail: String, meta: String,
            badges: List<String> = emptyList(), meConcerne: Boolean = false, registre: FluxItem.Registre = FluxItem.Registre.FIL,
        ) =
            MetaDuFil.lire(Json.parseToJsonElement(meta).jsonObject).let { lu ->
                ElementDuFil(
                    id = "$type:$id", type = type, date = date, titre = titre, detail = detail, badges = badges,
                    meConcerne = meConcerne, cible = CibleDuFil.Affaire(id), meta = lu, registre = registre,
                )
            }
        return listOf(
            element(
                41, "ticket_ouvert", le(0, 9), t.fuite, t.fuiteDetail,
                """{"ticket_id": 41, "affaire": {"natures": ["activite"], "lecture": null, "perimetre_libelle": "${t.parking}"}}""",
                badges = listOf("urgent"), meConcerne = true, registre = FluxItem.Registre.URGENT,
            ),
            element(
                12, "publication", le(0, 8), t.coupure, t.coupureDetail,
                affaire(debut = le(2, 9), etat = "a_venir", jours = 2, libelle = t.dans2Jours, natures = """["actualite", "calendrier"]""", ticket = 12),
            ),
            element(
                44, "ticket_mis_a_jour", le(0, 7), t.ramonage, t.ramonageDetail,
                affaire(
                    debut = le(0, 9), etat = "jour_j", jours = 0, libelle = t.jourJ, natures = """["calendrier"]""", ticket = 44,
                    lecture = t.lectureCopros, lieu = t.batimentB,
                ),
            ),
        )
    }

    /** `meta` d'une affaire datée, à la forme que sert coprofirst (`meta.affaire`) : le délai écrit par le serveur. */
    private fun affaire(
        debut: Instant, etat: String, jours: Int, libelle: String, natures: String, ticket: Int,
        lecture: String = "null", lieu: String = "",
    ) = """{"ticket_id": $ticket, "affaire": {"debut": "$debut", "fin": null,
        "echeance": {"etat": "$etat", "jours": $jours, "libelle": "$libelle", "plusieurs_jours": false},
        "natures": $natures, "lecture": $lecture, "perimetre_libelle": "$lieu"}}"""

    private val PARIS: ZoneId = ZoneId.of("Europe/Paris")

    /** Les textes de l'aperçu dans une langue ; `lectureCopros` : la pastille « qui la lit » telle que coprofirst la sert. */
    private class Textes(
        val fuite: String, val fuiteDetail: String, val parking: String,
        val coupure: String, val coupureDetail: String, val dans2Jours: String,
        val ramonage: String, val ramonageDetail: String, val jourJ: String, val batimentB: String,
        val lectureCopros: String,
    )

    /** « Qui la lit » : les copropriétaires (`lecturesServies` de l'iOS), aux textes servis dans la langue. */
    private fun lectureCopros(court: String, long: String, phrase: String, exclus: String) =
        """{"cle": "coproprietaires", "icones": ["key-round"], "court": "$court", "long": "$long", "titre": "$long",
        "profils": ["occupants", "copro_bailleurs"], "perimetre_reserve": false,
        "hors_perimetre": ["occupants", "copro_bailleurs"], "du_perimetre": "",
        "phrase": "$phrase", "exclus": "$exclus", "par_defaut": false, "avertissement": ""}"""

    private val FRANCAIS = Textes(
        fuite = "Fuite d'eau au plafond du parking",
        fuiteDetail = "<p>Niveau -1, place 12. Le plombier passe dans la <em>matinée</em>.</p>",
        parking = "Parking",
        coupure = "Coupure d'eau jeudi de 9 h à 12 h",
        coupureDetail = "Remplacement d'une vanne dans la cave du bâtiment A.",
        dans2Jours = "J-2",
        ramonage = "Ramonage des conduits de cheminée",
        ramonageDetail = "Le ramoneur passe dans les caves du bâtiment B.",
        jourJ = "Jour J",
        batimentB = "Bâtiment B",
        lectureCopros = lectureCopros(
            "Copropriétaires", "Copropriétaires (occupants et bailleurs)",
            "Lue par les copropriétaires (occupants et bailleurs), dans toute la copropriété.",
            "Pas les bailleurs (mandataires), ni les locataires.",
        ),
    )

    private val ANGLAIS = Textes(
        fuite = "Water leak from the car park ceiling",
        fuiteDetail = "<p>Level -1, space 12. The plumber is coming in the <em>morning</em>.</p>",
        parking = "Car park",
        coupure = "Water cut-off on Thursday from 9 am to 12 noon",
        coupureDetail = "A valve is being replaced in the cellar of building A.",
        dans2Jours = "D-2",
        ramonage = "Chimney flue sweeping",
        ramonageDetail = "The chimney sweep is coming to the cellars of building B.",
        jourJ = "Today",
        batimentB = "Building B",
        lectureCopros = lectureCopros(
            "Co-owners", "Co-owners (owner-occupiers and landlords)",
            "Read by co-owners (owner-occupiers and landlords), throughout the co-owned building.",
            "Not letting agents, nor tenants.",
        ),
    )
}
