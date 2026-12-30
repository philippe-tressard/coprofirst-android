// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import fr.coprofirst.app.charte.Couleurs
import fr.coprofirst.app.charte.Palettes
import fr.coprofirst.app.commun.CONTRASTE_DU_TEXTE
import fr.coprofirst.app.commun.contraste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #799 : aucun rôle de Material ne garde sa couleur par défaut — un rôle oublié sortait en lilas (le segment
 * choisi, le repère de l'onglet ouvert). Lu sur la classe : un rôle que Material ajoute se voit aussi.
 */
class ThemeCoproFirstTest {
    /** Les couleurs d'un objet, par nom : `Color` est une classe valeur, son accesseur rend un `long` au nom décoré. */
    private fun couleurs(objet: Any): Map<String, Color> = objet.javaClass.methods
        .filter { it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.javaPrimitiveType }
        .associate { it.name.removePrefix("get").substringBefore('-') to Color((it.invoke(objet) as Long).toULong()) }

    private fun chaqueSchema(juger: (nom: String, charte: Couleurs, schema: ColorScheme) -> Unit) =
        Palettes.parCode.forEach { (code, palette) ->
            juger("$code, clair", palette.clair, schema(palette.clair, sombre = false))
            juger("$code, sombre", palette.sombre, schema(palette.sombre, sombre = true))
        }

    @Test
    fun chaqueRoleDeMaterialVientDeLaCharte() = chaqueSchema { nom, charte, schema ->
        val roles = couleurs(schema)
        assertTrue("les rôles se lisent : ${roles.size}", roles.size >= 48)
        val jetons = couleurs(charte).values.toSet()
        assertEquals("$nom : hors de la charte", emptySet<String>(), roles.filterValues { it !in jetons }.keys)
    }

    @Test
    fun leChoixFaitSeLitSurSonFond() = chaqueSchema { nom, _, s ->
        listOf(
            "le segment choisi" to contraste(s.onSecondaryContainer, s.secondaryContainer),
            "le nom de l'onglet ouvert" to contraste(s.secondary, s.surfaceContainer),
            "tertiaryContainer" to contraste(s.onTertiaryContainer, s.tertiaryContainer),
            "inverseSurface" to contraste(s.inverseOnSurface, s.inverseSurface),
        ).forEach { (quoi, lu) -> assertTrue("$nom, $quoi : $lu", lu >= CONTRASTE_DU_TEXTE) }
    }
}
