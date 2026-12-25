// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import fr.coprofirst.api.modeles.CaseLot
import fr.coprofirst.api.modeles.EntreeLegende
import fr.coprofirst.api.modeles.EntreePlan
import fr.coprofirst.api.modeles.LotDeZone
import fr.coprofirst.api.modeles.NiveauDeMesLots
import fr.coprofirst.api.modeles.NiveauPlan
import fr.coprofirst.api.modeles.NiveauResume
import fr.coprofirst.api.modeles.Orientations
import fr.coprofirst.api.modeles.PlanResidence
import fr.coprofirst.api.modeles.Portion
import fr.coprofirst.api.modeles.SchemaCoupe
import fr.coprofirst.api.modeles.SigneChoix
import fr.coprofirst.api.modeles.SignePlan
import fr.coprofirst.api.modeles.ZoneAuTrait
import fr.coprofirst.api.modeles.ZonePlan
import fr.coprofirst.api.routes.LotsApi
import fr.coprofirst.api.routes.PlanApi
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/**
 * Le plan des lots, en LECTURE (#660) : le dessin se saisit au site (Paramétrage › Lots). Qui voit quoi est la règle du
 * serveur : `mesNiveaux` ne sert que les étages de MES lots, voisins déjà muets ; les autres routes refusent qui n'est ni du
 * conseil ni administrateur.
 */
interface ServicePlan {
    /** GET /plan/mes-niveaux. */
    suspend fun mesNiveaux(): List<NiveauDessine>

    /** GET /plan/niveaux : les étages dessinés, sans leur dessin. */
    suspend fun niveaux(): List<NiveauOffert>

    /** GET /plan/niveaux/{id}. */
    suspend fun niveau(id: Int): NiveauDessine

    /** GET /plan : les bâtiments vus d'en haut ; `null` : la résidence n'est pas située. */
    suspend fun residence(): ResidenceDessinee?

    /** GET /lots/schema-coupe : tous les lots, étage par étage, dessinés ou non. */
    suspend fun coupe(): Coupe

    companion object {
        /** `null` : l'installation ne sert pas le plan ; l'app n'en montre alors rien. */
        fun de(session: SessionOuverte): ServicePlan? =
            if (session.installation.sert(VersionContrat.PLAN_DES_LOTS)) ServicePlanApi(session) else null
    }
}

/** Les étages où ces lots sont dessinés, relevés parmi tous : ce que lit le conseil sur une fiche. */
suspend fun ServicePlan.niveauxDe(lots: Set<Int>): List<NiveauDessine> =
    if (lots.isEmpty()) emptyList() else niveaux().filter { niveau -> niveau.lots.any { it in lots } }.map { niveau(it.id) }

class ServicePlanApi(private val session: SessionOuverte) : ServicePlan {
    override suspend fun mesNiveaux() = lire { getPlanMesNiveaux().map { it.lu() } }
    override suspend fun niveaux() = lire { getPlanNiveaux().map { it.lu() } }
    override suspend fun niveau(id: Int) = lire { getPlanNiveauxNiveauId(id).lu() }
    override suspend fun residence() = lire { getPlan().lu() }
    override suspend fun coupe() = session.appeler { b, c -> LotsApi(b, c).getLotsSchemaCoupe().lu() }

    private suspend fun <T> lire(route: PlanApi.() -> T): T = session.appeler { b, c -> PlanApi(b, c).route() }
}

private fun List<Double>.enPoint() = PointPlan(this[0].toFloat(), this[1].toFloat())
private fun List<List<Double>>.enForme(): Forme = map { it.enPoint() }
private fun List<Double>.enVue() = Vue(this[0].toFloat(), this[1].toFloat(), this[2].toFloat(), this[3].toFloat())

private fun NiveauResume.lu() = NiveauOffert(id, batimentId, batiment, etage, libelle, lots.toSet())
private fun LotDeZone.lu() = LotDessine(id, nomDuLot, numero)

private fun ZoneAuTrait.lu() = zone(id, teinte, libelle, centre, points, seuils, lots, partagee)
private fun ZonePlan.lu() = zone(id, teinte, libelle, centre, points, seuils, lots, partagee)

private fun zone(
    id: Int, teinte: String, libelle: String, centre: List<Double>, points: List<List<Double>>, seuils: List<List<List<Double>>>, lots: List<LotDeZone>, partagee: Boolean?,
) = ZoneDessinee(id, teinte, libelle, centre.enPoint(), points.enForme(), seuils.map { it.enForme() }, lots.map { it.lu() }, partagee == true)

private fun NiveauDeMesLots.lu() = niveau(
    NiveauOffert(id, batimentId, batiment, etage, libelle, lots.toSet()), cadre, zones.map { it.lu() }, contours, orientations, legende, entrees, signes, legendeSignes, portions,
)

private fun NiveauPlan.lu() = niveau(
    NiveauOffert(id, batimentId, batiment, etage, libelle, lots.toSet()), cadre, zones.map { it.lu() }, contours, orientations, legende, entrees, signes, legendeSignes, portions,
)

/** Les deux routes servent le même étage, par deux types : celui de mes lots ne porte rien de ce que le conseil est seul à lire. */
private fun niveau(
    lui: NiveauOffert,
    cadre: List<Double>,
    zones: List<ZoneDessinee>,
    contours: List<List<List<Double>>>,
    orientations: Orientations,
    legende: List<EntreeLegende>,
    entrees: List<EntreePlan>?,
    signes: List<SignePlan>?,
    legendeSignes: List<SigneChoix>?,
    portions: List<Portion>?,
) = NiveauDessine(
    lui.id, lui.batimentId, lui.batiment, lui.libelle, lui.lots, cadre.enVue(), zones,
    contours = contours.map { it.enForme() },
    cotes = CotesDuPlan(orientations.haut.orEmpty(), orientations.droite.orEmpty(), orientations.bas.orEmpty(), orientations.gauche.orEmpty()),
    legende = legende.map { LigneDeLegende(it.teinte, it.libelle) },
    entrees = entrees.orEmpty().map { EntreeDessinee(it.depuis.enPoint(), it.vers.enPoint(), it.libelle, it.aCeNiveau) },
    signes = signes.orEmpty().map { SigneDessine(it.nature.value, it.point.enPoint(), it.angle?.value ?: 0, it.libelle, it.texte.orEmpty()) },
    legendeSignes = legendeSignes.orEmpty().map { LigneDeLegende(it.nature.value, it.libelle) },
    portions = portions.orEmpty().map { PortionDessinee(it.batimentId, it.batiment, it.cadre.enVue(), it.lots.toSet()) },
)

/** Seuls les bâtiments rattachés se montrent, nommés quand l'API le juge utile (`notable`). */
private fun PlanResidence.lu(): ResidenceDessinee? = if (situe != true) null else ResidenceDessinee(
    cadre = Vue(0f, 0f, largeur?.toFloat() ?: 0f, hauteur?.toFloat() ?: 0f),
    parcelles = parcelles.orEmpty().map { it.enForme() },
    batiments = contours.orEmpty().filter { it.batimentId != null }.map { contour ->
        BatimentDessine(contour.points.enForme(), contour.centre.enPoint(), if (contour.notable) contour.libelle?.nulSiVide() ?: contour.rang.toString() else null)
    },
    source = source.orEmpty(),
)

private fun CaseLot.lu() = CaseDeLot(id, numero, numeroUsage?.nulSiVide(), libelleNature, nomDuLot, nomCourant?.nulSiVide(), photos.orEmpty())

private fun SchemaCoupe.lu() = Coupe(
    batiments = batiments.map { b -> BlocDeCoupe("bat-${b.id}", b.libelle, b.niveaux.map { RangeeDeCoupe(it.libelle, it.lots.map { l -> l.lu() }) }) },
    sousSols = sousSols.map { s ->
        BlocDeCoupe("ss${s.etage}", s.libelle, s.circulations.map { RangeeDeCoupe(it.libelle.orEmpty(), it.lots.map { l -> l.lu() }) }, s.photos.orEmpty())
    },
    nonSitues = nonSitues.map { it.lu() },
)
