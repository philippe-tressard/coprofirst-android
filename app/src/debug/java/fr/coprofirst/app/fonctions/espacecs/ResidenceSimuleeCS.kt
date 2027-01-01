// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.acces.DemandesSimulees
import fr.coprofirst.app.commun.arrivee.ArriveesSimulees
import fr.coprofirst.app.commun.arrivee.LotsDuNomSimules
import fr.coprofirst.app.commun.perimetres.FixturesPerimetres
import fr.coprofirst.app.commun.plan.FixturesPlan
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Le côté SERVEUR de l'Espace CS pour les tests (JVM et d'interface) : chaque route sert sa
 * réponse de `FixturesEspaceCS`, et les gestes la changent comme le serveur (un compte ou
 * une commande traités quittent la file ; traités deux fois, refusés). Les tests branchent
 * `repondre` sur leur serveur local ; l'app passe par son vrai client.
 */
class ResidenceSimuleeCS {
    private val comptes = lire(FixturesEspaceCS.COMPTES)
    private val commandes = lire(FixturesEspaceCS.COMMANDES)

    /** L'annuaire du conseil et du syndic, que les PUT réécrivent. */
    val annuaire = AnnuaireSimuleCS()

    /** Ce que les personnes ont dit de leur arrivée ou de leur achat (#737). */
    val arrivees = ArriveesSimulees()

    /** Les lots au seul nom de famille, à confirmer par le conseil (#771). */
    val lotsDuNom = LotsDuNomSimules()

    /** Deux locataires sur un même lot (#788) : aucun d'abord. */
    val locataires = LocatairesSimules()

    /** Les clés et le matériel de la copropriété (#814). */
    val materiel = MaterielSimule()

    /** Les demandes de badge et le stock (#812). */
    var demandes = DemandesSimulees()

    /** La correction des badges et des télécommandes (#821). */
    val parc = ParcSimule()

    /** La liste de tous les badges sert aussi ceux du stock. */
    var stockDansLeParc = false

    /** Le contrat 4.55.0 (#841) : chaque accès du parc porte la clé de son porteur, et le badge 9 est à un homonyme d'« Alix Exemple ». */
    var clesDePorteur = false

    /** Le statut de la personne 31, dont la fiche se lit (#737 : un locataire se voit proposer un bail). */
    var statutDeLaPersonne = "copropriétaire_bailleur"

    /** Les requêtes reçues : « MÉTHODE /chemin corps ». */
    val recues: MutableList<String> = CopyOnWriteArrayList()

    /** Le statut à rendre à la prochaine lecture du parc (`null` : la réponse servie). */
    var parcEnEchec: Int? = null

    /** Le statut à rendre aux lectures des constats du parc (`null` : les constats servis). */
    var constatsEnEchec: Int? = null

    /** Le nombre de badges d'un grand parc à servir à la place des badges ordinaires (`0` : ceux-ci, #539). */
    var grandParc: Int = 0

    /** Le statut à rendre au journal des courriels (`null` : il se lit). */
    var courrielsEnEchec: Int? = null

    /** Ce qu'il advient du message de bienvenue au groupe, s'il est demandé (#795) ; `null` : le serveur ne sert pas `groupe`. */
    var groupe: String? = null

    /** La résidence n'a dessiné aucun étage (#660) : la coupe seule. */
    var aucunEtageDessine: Boolean = false

    /** Une installation plus récente sert une teinte et un signe nés après cette version (#660). */
    var planPlusRecent: Boolean = false

    fun repondre(methode: String, chemin: String, corps: String): Pair<Int, String> {
        recues += "$methode $chemin $corps".trim()
        val route = chemin.substringBefore('?').removePrefix("/api")
        // Hors du verrou : une photo peut être retenue en route sans arrêter le reste.
        return materiel.repondre(methode, route, corps) ?: servir(methode, chemin, route, corps)
    }

    @Synchronized
    private fun servir(methode: String, chemin: String, route: String, corps: String): Pair<Int, String> {
        compteTraite.matchEntire(route)?.let { m -> return traiterCompte(m.groupValues[1].toInt(), corps) }
        commandeTraitee.matchEntire(route)?.let { m -> return traiterCommande(m.groupValues[1].toInt(), corps) }
        if (methode == "POST" && accueil.matches(route)) return 200 to FixturesEspaceCS.accueil(issueDuGroupe(corps))
        demandes.repondre(methode, route, chemin.substringAfter('?', ""), corps)?.let { return it }
        parc.repondre(methode, route, chemin.substringAfter('?', ""), corps) { if (it == "vigik") vigiks() else telecommandes() }?.let { return it }
        annuaire.repondre(methode, route, corps, chemin.substringAfter('?', ""))?.let { return it }
        arrivees.repondre(methode, route, corps)?.let { return it }
        lotsDuNom.repondre(route, corps)?.let { return it }
        locataires.repondre(methode, route, corps)?.let { return it }
        if (aucunEtageDessine && route == "/plan/niveaux") return 200 to "[]"
        FixturesPlan.repondre(methode, route)?.let { (code, plan) ->
            return code to if (planPlusRecent) plan.replace("\"sortie_parking\"", "\"signe_a_venir\"").replace("\"escalier\"", "\"teinte_a_venir\"") else plan
        }
        annonceGeste.matchEntire(route)?.let { m -> return gesteAnnonce(methode, m.groupValues[1].toInt(), m.groupValues[2]) }
        return when ("$methode $route") {
            "GET /admin/comptes-en-attente" -> 200 to JsonArray(comptes).toString()
            "GET /admin/commandes-acces" -> 200 to JsonArray(commandes).toString()
            "GET /acces/admin/vigiks" -> parcEnEchec?.let { it to """{"detail": "Accès réservé au conseil syndical"}""" }
                ?: (200 to if (grandParc > 0) FixturesEspaceCS.grandParc(grandParc) else vigiks())
            "GET /acces/admin/telecommandes" -> 200 to telecommandes()
            "GET /acces/admin/constats-badges" -> constats(FixturesEspaceCS.CONSTATS_BADGES)
            "GET /acces/admin/constats-telecommandes" -> constats(FixturesEspaceCS.CONSTATS_TELECOMMANDES)
            "GET /courriels-affaires" ->
                courrielsEnEchec?.let { it to "{}" } ?: (200 to FixturesAnnoncesCourriels.journal(chemin.substringAfter('?', "")))
            "GET /suivi-affaires" -> 200 to if (chemin.contains("mode=entretien")) FixturesReporting.ENTRETIEN else FixturesReporting.AFFAIRES
            "GET /reporting/renouvellements" -> 200 to FixturesReporting.RENOUVELLEMENTS
            "GET /perimetres" -> 200 to FixturesPerimetres.ARBRE
            "POST /perimetres/libelle" -> {
                val codes = Json.parseToJsonElement(corps).jsonObject["codes"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                200 to FixturesPerimetres.libelle(codes)
            }
            "GET /annonces-hall" -> 200 to if (chemin.contains("archivees=true")) {
                FixturesAnnoncesCourriels.ARCHIVEES
            } else {
                FixturesAnnoncesCourriels.ACTIVES
            }
            "POST /annonces-hall" -> {
                val titre = Json.parseToJsonElement(corps).jsonObject["titre"]?.jsonPrimitive?.content.orEmpty()
                if (titre.isBlank()) 422 to """{"detail": "Le titre est requis"}""" else 201 to FixturesAnnoncesCourriels.creee(titre)
            }
            "GET /admin/fiches/recherche" -> 200 to when {
                chemin.contains("a_verifier=true") -> FixturesFiches.AUCUNE
                chemin.contains("objet=lots") -> FixturesFiches.LOTS
                else -> FixturesFiches.PERSONNES
            }
            "GET /admin/fiches/personnes/31" -> 200 to personne()
            "GET /admin/fiches/sans-compte/bail-5" -> 200 to FixturesFiches.SANS_COMPTE
            "GET /admin/fiches/lots/12" -> 200 to FixturesFiches.LOT
            else -> 404 to """{"detail": "Not Found"}"""
        }
    }

    private fun personne(): String {
        val servie = Json.parseToJsonElement(FixturesFiches.PERSONNE.replaceFirst("copropriétaire_bailleur", statutDeLaPersonne)).jsonObject
        return JsonObject(servie + ("commandes" to JsonArray(servie.getValue("commandes").jsonArray + demandes.surLaFiche()))).toString()
    }

    private fun telecommandes() = parc.tel("telecommande", avecCles(FixturesEspaceCS.TELECOMMANDES))

    private fun vigiks(): String = parc.tel("vigik", vigiksServis())

    private fun vigiksServis(): String = when {
        stockDansLeParc -> JsonArray(lire(FixturesEspaceCS.VIGIKS) + demandes.enStock()).toString()
        clesDePorteur -> avecCles(JsonArray(lire(FixturesEspaceCS.VIGIKS) + lire(FixturesEspaceCS.HOMONYME)).toString())
        else -> FixturesEspaceCS.VIGIKS
    }

    private fun avecCles(servis: String): String = if (!clesDePorteur) servis else JsonArray(
        lire(servis).map { it.jsonObject }.map { JsonObject(it + ("porteur_cle" to JsonPrimitive("cle-${it.getValue("porteur_id")}-${it["prestataire_id"]}-${it["porteur_sans_compte"]}"))) },
    ).toString()

    private fun issueDuGroupe(corps: String): String? =
        groupe?.let { if (Json.parseToJsonElement(corps).jsonObject["partager_whatsapp"]?.jsonPrimitive?.content == "true") it else "non_demande" }

    private fun constats(servis: String): Pair<Int, String> =
        constatsEnEchec?.let { it to """{"detail": "Constat indisponible"}""" } ?: (200 to servis)

    /** Un compte qu'un autre membre du conseil a traité entre-temps : le traiter ici est refusé (409). */
    @Synchronized
    fun traiterAilleurs(id: Int) {
        comptes.removeAll { it.id() == id }
    }

    private fun traiterCompte(id: Int, corps: String): Pair<Int, String> {
        if (comptes.none { it.id() == id }) return 409 to """{"detail": "Compte déjà traité"}"""
        comptes.removeAll { it.id() == id }
        val valider = Json.parseToJsonElement(corps).jsonObject["action"]?.jsonPrimitive?.content == "valider"
        if (valider) locataires.compteValide()
        return 200 to FixturesEspaceCS.traite(id, valider)
    }

    private fun traiterCommande(id: Int, corps: String): Pair<Int, String> {
        if (commandes.none { it.id() == id }) return 409 to """{"detail": "Commande déjà traitée"}"""
        commandes.removeAll { it.id() == id }
        val accepter = Json.parseToJsonElement(corps).jsonObject["action"]?.jsonPrimitive?.content == "accepter"
        return 200 to FixturesEspaceCS.commandeTraitee(accepter)
    }

    /** PATCH (archiver), POST …/renvoyer-email, DELETE d'une affiche. */
    private fun gesteAnnonce(methode: String, id: Int, suite: String): Pair<Int, String> = when {
        methode == "PATCH" && suite.isEmpty() -> 200 to FixturesAnnoncesCourriels.creee("Affiche $id")
        methode == "POST" && suite == "/renvoyer-email" -> 204 to ""
        methode == "DELETE" && suite.isEmpty() -> 204 to ""
        else -> 404 to """{"detail": "Not Found"}"""
    }

    private companion object {
        val compteTraite = Regex("""/admin/comptes/(\d+)/traiter""")
        val commandeTraitee = Regex("""/admin/commandes-acces/(\d+)/traiter""")
        val accueil = Regex("""/admin/utilisateurs/\d+/accueil-arrivant""")
        val annonceGeste = Regex("""/annonces-hall/(\d+)(/renvoyer-email)?""")

        fun lire(json: String) = Json.parseToJsonElement(json).jsonArray.toMutableList()

        fun kotlinx.serialization.json.JsonElement.id() = jsonObject["id"]?.jsonPrimitive?.int
    }
}
