// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.plan.FixturesPlan
import fr.coprofirst.app.fonctions.espacecs.LocatairesSimules
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Le côté SERVEUR de « Mes lots & accès » pour les tests (JVM et d'interface) : chaque
 * route sert sa réponse de `FixturesMonLot`, et les gestes la changent comme le serveur
 * (un accès déclaré s'ajoute, un accès perdu le reste). Les tests branchent `repondre` sur
 * leur serveur local ; l'app, elle, passe par son vrai client.
 */
class ResidenceSimulee(
    var moi: String = FixturesMonLot.moiConseil,
    /** Les lots servis : une autre langue les sert autrement (#517). */
    var mesLots: String = FixturesMonLot.MES_LOTS,
    /** Les badges servis : une installation peut en servir plus que le porteur ne doit lire. */
    vigiksServis: String = FixturesMonLot.MES_VIGIKS,
    /** Les baux du conseil (`FixturesBauxCS`, #664) ; `null` : ceux du bailleur, et un sans bailleur. */
    bauxDuConseil: String? = null,
) {
    private val vigiks = lire(vigiksServis)
    private val telecommandes = lire(FixturesMonLot.MES_TELECOMMANDES)

    /** Les baux du conseil : les baux du bailleur, et celui d'un arrivant sans bailleur (#636). */
    private val bauxConseil = bauxDuConseil?.let(::lire)
        ?: lire(FixturesMonLot.BAUX).apply { add(Json.parseToJsonElement(FixturesMonLot.BAIL_SANS_BAILLEUR)) }

    /** Les badges du lot d'un bail, que le conseil remet et reprend (#664). */
    private val badgesDuBail = lire(FixturesBauxCS.BADGES)

    /** Le bail dont la correction échoue (`null` : aucune) : une correction de personne peut s'arrêter en route. */
    var correctionEnEchec: Int? = null

    /** L'historique d'un bail et les baux supprimés, tels qu'ils se servent (#676) ; `null` : la lecture échoue. */
    var gestesDuBail: String? = FixturesHistorique.GESTES
    var bauxSupprimes: String? = "[]"

    /** Les baux du locataire ; `null` : la lecture échoue. */
    var locations: String? = FixturesHistorique.LOCATIONS

    /** Les baux du bailleur ; `null` : la lecture échoue (#712). */
    var mesBaux: String? = FixturesMonLot.BAUX

    /** Le PDF de « Ma fiche » (#696), ou le refus du serveur qui en borne le nombre. */
    var pdfDeMaFiche: Pair<Int, String> = 200 to "%PDF-1.7 ma fiche"

    /** Les étages de mes lots (#660) ; `null` : la lecture échoue. */
    var mesNiveaux: String? = FixturesPlan.MES_NIVEAUX

    /** Les lots à rendre, les locataires sans bail et les commentaires (#716). */
    val retours = RetoursSimules(this)

    /** Les locataires qui se sont suivis sur un lot (#788), aux Archives du conseil : aucun d'abord. */
    val locataires = LocatairesSimules()

    /** Les demandes de badge et leur suivi (#812) ; `null` : l'installation ne les suit pas. */
    var demandes: DemandesSimulees? = null

    internal fun lue(servie: String?) = servie?.let { 200 to it } ?: (500 to """{"detail": "Erreur interne"}""")

    /** Les requêtes reçues : « MÉTHODE /chemin corps ». */
    val recues = mutableListOf<String>()

    @Synchronized
    fun repondre(methode: String, chemin: String, corps: String): Pair<Int, String> {
        recues += "$methode $chemin $corps".trim()
        val route = chemin.substringBefore('?').removePrefix("/api")
        perdu.matchEntire(route)?.let { m ->
            val liste = if (m.groupValues[1] == "vigiks") vigiks else telecommandes
            val i = liste.indexOfFirst { it.jsonObject["id"]?.jsonPrimitive?.int == m.groupValues[2].toInt() }
            if (i < 0) return 404 to """{"detail": "Accès introuvable"}"""
            liste[i] = JsonObject(liste[i].jsonObject + ("statut" to JsonPrimitive("perdu")))
            return 200 to FixturesMonLot.PERDU
        }
        demandes?.repondre(methode, route, chemin.substringAfter('?', ""), corps)?.let { return it }
        retours.repondre(methode, route, corps)?.let { return it }
        locataires.repondre(methode, route, corps)?.let { return it }
        if (historiqueDuBail.matches(route)) return lue(gestesDuBail)
        if (supprimes.matches(route)) return lue(bauxSupprimes)
        bienvenue.matchEntire(route)?.let { m -> return accueillir(m.groupValues[1].toInt(), corps) }
        accesDuBail.matchEntire(route)?.let { m -> return badges(m.groupValues[1].toInt(), m.groupValues[2], corps) }
        accesDuBailDuBailleur.matchEntire(route)?.let { m -> return badgesDuBailleur(m.groupValues[1].toInt(), m.groupValues[2], corps) }
        arrivant.matchEntire(route)?.let { m -> return corrigerOuTerminer(m.groupValues[1].toInt(), m.groupValues[2], corps) }
        personneExterieure.matchEntire(route)?.let { m -> return confier(methode, m.groupValues[1], m.groupValues[2].toInt(), corps) }
        return when ("$methode $route") {
            "GET /auth/me" -> 200 to moi
            "GET /lots/mes-lots" -> 200 to mesLots
            "GET /acces/mes-vigiks" -> 200 to JsonArray(vigiks).toString()
            "GET /acces/mes-telecommandes" -> 200 to JsonArray(telecommandes).toString()
            "GET /bailleur/mes-acces-recus" -> 200 to FixturesMonLot.ACCES_RECUS
            "GET /plan/mes-niveaux" -> lue(mesNiveaux)
            "GET /ma-fiche" -> 200 to FixturesMaFiche.FICHE
            "GET /ma-fiche/pdf" -> pdfDeMaFiche
            "GET /bailleur/mes-locations" -> lue(locations)
            "GET /bailleur/mes-baux" -> lue(mesBaux)
            "GET /bailleur/baux-du-conseil" -> 200 to JsonArray(bauxConseil).toString()
            "GET /bailleur/acces-des-baux-du-conseil" -> badgesDesBaux(bauxConseil, badgesDuBail)
            "GET /bailleur/acces-des-baux" -> badgesDesBaux(lire(FixturesMonLot.BAUX), accesDuBailleur())
            "GET /lots/admin/tous" -> 200 to mesLots
            "POST /bailleur/arrivants" -> enregistrerArrivant(corps)
            "POST /acces/commandes" -> commander(corps)
            "GET /acces/commandes/conditions" -> 200 to FixturesMonLot.CONDITIONS
            "GET /acces/mes-commandes" -> 200 to "[]"
            "POST /acces/declarer-badge" -> declarer(corps)
            else -> 404 to """{"detail": "Not Found"}"""
        }
    }

    /** Le serveur : un bail par lot, sans bailleur ; le bail en cours du lot se termine. Le nom est exigé. */
    private fun enregistrerArrivant(corps: String): Pair<Int, String> {
        val envoyee = Json.parseToJsonElement(corps).jsonObject
        // Un compte (#737) porte son nom : le serveur le lit de lui.
        val saisie = if ("locataire_id" in envoyee) JsonObject(envoyee + ("locataire_nom" to JsonPrimitive("EXEMPLE"))) else envoyee
        if (saisie["locataire_nom"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) {
            return 422 to """{"detail": "Le nom du locataire est requis"}"""
        }
        val nom = listOfNotNull(saisie["locataire_prenom"], saisie["locataire_nom"]).joinToString(" ") { it.jsonPrimitive.content }
        val lots = saisie["lot_ids"]?.jsonArray.orEmpty().map { it.jsonPrimitive.int }
        val crees = lots.map { lot ->
            bauxConseil.indices.filter { bauxConseil[it].jsonObject["lot_id"]?.jsonPrimitive?.int == lot && actif(bauxConseil[it]) }
                .forEach { i -> bauxConseil[i] = avec(bauxConseil[i], "statut" to JsonPrimitive("termine")) }
            val bail = JsonObject(
                Json.parseToJsonElement(FixturesMonLot.BAIL_SANS_BAILLEUR).jsonObject + mapOf(
                    "id" to JsonPrimitive(100 + bauxConseil.size), "lot_id" to JsonPrimitive(lot),
                    "locataire_nom" to saisie.getValue("locataire_nom"),
                    "locataire_prenom" to (saisie["locataire_prenom"] ?: JsonNull),
                    // La clé se calcule du nom, comme au serveur : gardée du modèle, elle rangeait l'arrivant chez Camille EXEMPLE.
                    "locataire_nom_affiche" to JsonPrimitive(nom), "locataire_cle" to JsonPrimitive("nom:${nom.lowercase()}"),
                ) + entreeServie(saisie["date_entree"]),
            )
            bauxConseil += bail
            bail
        }
        return 201 to JsonArray(crees).toString()
    }

    /** La diffusion au groupe WhatsApp est-elle allumée ? Éteinte, le message part au fil seul. */
    var diffusionAuGroupe = true

    /** Une fois par personne : l'envoi se pose sur tous ses baux, et le second est refusé (409), comme le serveur. */
    private fun accueillir(bail: Int, corps: String): Pair<Int, String> {
        val cle = { b: JsonElement -> b.jsonObject["locataire_cle"]?.jsonPrimitive?.content }
        val servi = bauxConseil.firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.int == bail } ?: return 404 to """{"detail": "Bail introuvable"}"""
        if (servi.jsonObject["bienvenue_publiee"]?.jsonPrimitive?.content == "true") {
            return 409 to """{"detail": "Le message de bienvenue de ce locataire a déjà été publié."}"""
        }
        bauxConseil.indices.filter { cle(bauxConseil[it]) == cle(servi) }.forEach { bauxConseil[it] = avec(bauxConseil[it], "bienvenue_publiee" to JsonPrimitive(true)) }
        val demande = Json.parseToJsonElement(corps).jsonObject["partager_whatsapp"]?.jsonPrimitive?.content == "true"
        return 201 to """{"ticket_id": 61, "whatsapp": ${demande && diffusionAuGroupe}}"""
    }

    /** La règle du serveur : lire est ouvert, écrire demande `acces_par_le_conseil` ; rendre sans rien nommer rend tout. */
    private fun badges(bail: Int, suite: String, corps: String): Pair<Int, String> {
        val servi = bauxConseil.firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.int == bail }?.jsonObject
            ?: return 404 to """{"detail": "Bail introuvable"}"""
        if (suite == "acces") return 200 to JsonArray(badgesDuBail.filter { lot(it) == 15 || lot(it) == lot(servi) }).toString()
        if (suite == "acces/historique") return 200 to FixturesBauxCS.HISTORIQUE
        if (servi["acces_par_le_conseil"]?.jsonPrimitive?.content != "true") return 403 to """{"detail": "Accès interdit"}"""
        return deplacer(badgesDuBail, servi, suite == "remettre-acces", corps)
    }

    /** Remettre au locataire de ce bail, ou rendre ce qu'il a en main : ceux que le corps nomme, ou TOUS quand il ne nomme rien. */
    private fun deplacer(badges: MutableList<JsonElement>, servi: JsonObject, remis: Boolean, corps: String): Pair<Int, String> {
        val nommes = Json.parseToJsonElement(corps.ifBlank { "{}" }).jsonObject.let { choix ->
            listOf("vigik" to "vigik_ids", "telecommande" to "tc_ids").flatMap { (type, champ) ->
                choix[champ]?.jsonArray.orEmpty().map { type to it.jsonPrimitive.int }
            }
        }
        val rendus = mutableListOf<JsonElement>()
        badges.forEachIndexed { i, badge ->
            val o = badge.jsonObject
            val vise = (o.getValue("type").jsonPrimitive.content to o.getValue("id").jsonPrimitive.int) in nommes || (!remis && nommes.isEmpty())
            if (!vise || (!remis && !revient(badge, servi))) return@forEachIndexed
            badges[i] = avec(badge, "chez_locataire" to JsonPrimitive(remis), "bail_id" to if (remis) servi.getValue("id") else JsonNull, "recommande" to JsonPrimitive(!remis))
            rendus += badges[i]
        }
        return 200 to JsonArray(rendus).toString()
    }

    /** Ce que le serveur refuse au bailleur (400, sa phrase) ; `null` : rien. */
    var refusAuBailleur: String? = null

    /** Les routes du bailleur (#681) : les badges de TOUS ses lots, et le geste s'écrit dans « Mes badges ». */
    private fun badgesDuBailleur(bail: Int, suite: String, corps: String): Pair<Int, String> {
        val servi = lire(FixturesMonLot.BAUX).firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.int == bail }?.jsonObject
            ?: return 404 to """{"detail": "Bail introuvable"}"""
        val siens = accesDuBailleur(servi).toMutableList()
        if (suite == "acces") return 200 to JsonArray(siens).toString()
        if (suite == "acces/historique") return 200 to FixturesBauxCS.HISTORIQUE
        refusAuBailleur?.let { return 400 to """{"detail": "$it"}""" }
        val reponse = deplacer(siens, servi, suite == "transferer-acces", corps)
        listOf(vigiks, telecommandes).flatMap { liste -> liste.indices.map { liste to it } }.zip(siens).forEach { (place, badge) ->
            val (liste, i) = place
            liste[i] = avec(liste[i], "chez_locataire" to badge.jsonObject.getValue("chez_locataire"), "bail_id" to badge.jsonObject.getValue("bail_id"))
        }
        return reponse
    }

    /** La lecture groupée échoue-t-elle ? « Impossible de lire » se dit alors sous chaque bail. */
    var badgesIllisibles = false

    /** Sous chaque bail en cours, les badges de SON lot et ceux qu'il a déjà reçus (`badges_par_bail`, coprofirst#3955). */
    private fun badgesDesBaux(baux: List<JsonElement>, badges: List<JsonElement>): Pair<Int, String> {
        if (badgesIllisibles) return 500 to """{"detail": "Erreur interne"}"""
        return 200 to JsonArray(
            baux.filter(::actif).map { bail ->
                val siens = badges.filter { lot(it) == lot(bail) || it.jsonObject["bail_id"] == bail.jsonObject["id"] }
                JsonObject(mapOf("bail_id" to bail.jsonObject.getValue("id"), "acces" to JsonArray(siens)))
            },
        ).toString()
    }

    /** Les badges du bailleur, tels que les routes d'un bail les servent (`AccesOut`) ; recommandés : ceux du lot de `bail`, en main. */
    private fun accesDuBailleur(bail: JsonElement? = null): List<JsonElement> = listOf("vigik" to vigiks, "telecommande" to telecommandes).flatMap { (type, liste) ->
        liste.map { badge ->
            val o = badge.jsonObject
            val actif = o["statut"]?.jsonPrimitive?.content == "actif"
            avec(
                badge, "type" to JsonPrimitive(type), "bail_id" to (o["bail_id"] ?: JsonNull), "lot_label" to (o["lot_libelle"] ?: JsonNull),
                "eligible_transfert" to JsonPrimitive(actif), "motif_non_eligible" to if (actif) JsonNull else JsonPrimitive("Accès inactif"),
                "recommande" to JsonPrimitive(actif && bail != null && lot(badge) == lot(bail) && o["chez_locataire"]?.jsonPrimitive?.content != "true"),
            )
        }
    }

    /** `se_rend` du serveur : remis par ce bail, ou chez le locataire de son lot sans qu'un bail l'ait remis. */
    private fun revient(badge: JsonElement, bail: JsonElement): Boolean {
        val o = badge.jsonObject
        if (o["chez_locataire"]?.jsonPrimitive?.content != "true") return false
        val remisPar = o["bail_id"]?.jsonPrimitive?.intOrNull ?: return lot(badge) == lot(bail)
        return remisPar == bail.jsonObject["id"]?.jsonPrimitive?.int
    }

    private fun lot(objet: JsonElement) = objet.jsonObject["lot_id"]?.jsonPrimitive?.int

    /** `entree_servie` : sans date, l'API sert le jour de la SAISIE et le dit (`date_entree_connue`). */
    private fun entreeServie(date: JsonElement?): Map<String, JsonElement> = mapOf(
        "date_entree" to if (date == null || date is JsonNull) JsonPrimitive("2026-12-23") else date,
        "date_entree_connue" to JsonPrimitive(date != null && date !is JsonNull),
    )

    /**
     * PATCH corrige, POST …/terminer termine — une date à venir n'éteint rien avant ce jour (coprofirst#4132) —, POST
     * …/annuler-sortie la reprend, sauf si un arrivant attend : la réponse est le bail, comme le serveur.
     */
    private fun corrigerOuTerminer(id: Int, suite: String, corps: String): Pair<Int, String> {
        val i = bauxConseil.indexOfFirst { it.jsonObject["id"]?.jsonPrimitive?.int == id }
        if (i < 0) return 404 to """{"detail": "Bail introuvable"}"""
        if (id == correctionEnEchec) return 409 to """{"detail": "Bail en cours de modification"}"""
        if (suite == "/annuler-sortie") {
            val attendu = bauxConseil.indices.any { it != i && actif(bauxConseil[it]) && lot(bauxConseil[it]) == lot(bauxConseil[i]) }
            if (attendu) return 409 to """{"detail": "Un autre locataire est déjà attendu sur ce lot"}"""
            bauxConseil[i] = avec(bauxConseil[i], "statut" to JsonPrimitive("actif"), "date_sortie_reelle" to JsonNull)
            return 200 to bauxConseil[i].toString()
        }
        val modifs = Json.parseToJsonElement(corps).jsonObject
        bauxConseil[i] = if (suite == "/terminer") {
            val sortie = modifs["date_sortie_reelle"] ?: JsonNull
            val aVenir = sortie !is JsonNull && LocalDate.parse(sortie.jsonPrimitive.content) > LocalDate.now(FormatsDuSite.PARIS)
            avec(bauxConseil[i], "statut" to JsonPrimitive(if (aVenir) "en_cours_sortie" else "termine"), "date_sortie_reelle" to sortie)
        } else {
            // Un `null` envoyé efface, un champ absent reste (`exclude_unset` du serveur).
            JsonObject(bauxConseil[i].jsonObject + modifs + if ("date_entree" in modifs) entreeServie(modifs["date_entree"]) else emptyMap())
        }
        return 200 to bauxConseil[i].toString()
    }

    private fun actif(bail: JsonElement) = bail.jsonObject["statut"]?.jsonPrimitive?.content != "termine"

    private fun avec(bail: JsonElement, vararg champs: Pair<String, JsonElement>) =
        JsonObject(bail.jsonObject + champs)

    /** La règle du serveur : un lot qui n'est pas le sien est refusé. */
    private fun commander(corps: String): Pair<Int, String> {
        val lot = Json.parseToJsonElement(corps).jsonObject["lot_id"]?.jsonPrimitive?.int
        val siens = Json.parseToJsonElement(mesLots).jsonArray.map { it.jsonObject["id"]?.jsonPrimitive?.int }
        return if (lot in siens) 201 to FixturesMonLot.COMMANDE else 403 to """{"detail": "Vous n'êtes pas associé à ce lot"}"""
    }

    /**
     * PUT confie le badge (la fiche servie remplace l'ancienne), DELETE le reprend (204) — la règle du
     * serveur : un badge que le lecteur ne peut pas confier est refusé.
     */
    private fun confier(methode: String, type: String, id: Int, corps: String): Pair<Int, String> {
        val liste = if (type == "vigik") vigiks else telecommandes
        val i = liste.indexOfFirst { it.jsonObject["id"]?.jsonPrimitive?.int == id }
        if (i < 0 || liste[i].jsonObject["peut_confier"]?.jsonPrimitive?.content != "true") {
            return 403 to """{"detail": "Ce badge ne se confie pas"}"""
        }
        if (methode == "DELETE") {
            liste[i] = JsonObject(liste[i].jsonObject + ("personne_exterieure" to JsonNull))
            return 204 to ""
        }
        val personne = JsonObject(Json.parseToJsonElement(corps).jsonObject + ("id" to JsonPrimitive(9)))
        liste[i] = JsonObject(liste[i].jsonObject + ("personne_exterieure" to personne))
        return 200 to personne.toString()
    }

    private fun declarer(corps: String): Pair<Int, String> {
        val demande = Json.parseToJsonElement(corps).jsonObject
        val code = demande["code"]?.jsonPrimitive?.content.orEmpty()
        val type = demande["type"]?.jsonPrimitive?.content.orEmpty()
        if ((vigiks + telecommandes).any { it.jsonObject["code"]?.jsonPrimitive?.content == code }) {
            return 409 to """{"detail": "${if (type == "vigik") "Vigik" else "Télécommande"} déjà enregistré sur votre compte"}"""
        }
        val id = 100 + vigiks.size + telecommandes.size
        (if (type == "vigik") vigiks else telecommandes) += buildJsonObject {
            put("id", id)
            put("code", code)
            put("statut", "actif")
            put("chez_locataire", false)
            put("perimetre_cible", JsonArray(emptyList()))
            put("perimetre_libelle", "")
            put("cree_le", "2026-11-15T10:00:00Z")
        }
        return 201 to FixturesMonLot.declare(code, type, importResolu = code.startsWith("IMPORT"))
    }

    private companion object {
        val perdu = Regex("""/acces/(vigiks|telecommandes)/(\d+)/perdu""")
        val personneExterieure = Regex("""/acces/(vigik|telecommande)/(\d+)/personne-exterieure""")
        val arrivant = Regex("""/bailleur/arrivants/(\d+)(/terminer|/annuler-sortie)?""")
        val historiqueDuBail = Regex("""/bailleur/(baux|arrivants|mes-locations)/\d+/historique""")
        val supprimes = Regex("""/bailleur/(baux-supprimes|baux-supprimes-du-conseil|mes-locations-supprimees)""")
        val bienvenue = Regex("""/bailleur/arrivants/(\d+)/bienvenue""")
        val accesDuBail = Regex("""/bailleur/arrivants/(\d+)/(acces|acces/historique|remettre-acces|rendre-acces)""")
        val accesDuBailDuBailleur = Regex("""/bailleur/baux/(\d+)/(acces|acces/historique|transferer-acces|recuperer-acces)""")

        fun lire(json: String) = Json.parseToJsonElement(json).jsonArray.toMutableList()
    }
}
