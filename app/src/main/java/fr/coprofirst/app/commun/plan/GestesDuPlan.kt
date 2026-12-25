// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.plan

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Déplacer et agrandir un plan au doigt, comme le site : deux doigts agrandissent autour de leur milieu, qui reste sous eux ;
 * un doigt déplace le plan AGRANDI, et laisse défiler la page quand il est entier. Un déplacement n'est pas un toucher : la
 * zone sous le doigt ne s'ouvre pas.
 */
internal fun Modifier.gestesDuPlan(cadre: Vue, vue: () -> Vue, changer: (Vue) -> Unit, toucher: (PointPlan) -> Unit): Modifier =
    pointerInput(cadre) {
        fun cadrage(v: Vue) = Cadrage(v, size.width.toFloat(), size.height.toFloat())

        fun suivre(evenement: PointerEvent, plusieurs: Boolean) {
            val avant = evenement.calculateCentroid(useCurrent = false)
            val apres = evenement.calculateCentroid(useCurrent = true)
            // Un doigt qui vient de se poser n'a pas d'avant : il compte à l'événement suivant.
            if (!avant.isSpecified || !apres.isSpecified) return
            val depart = vue()
            val agrandie = if (plusieurs) {
                ZoomDuPlan.zoomer(depart, evenement.calculateZoom(), cadrage(depart).point(avant.x, avant.y), cadre)
            } else {
                depart
            }
            // L'échelle RÉELLE, après la borne du zoom : le plan reste sous les doigts.
            val echelle = cadrage(agrandie).echelle
            changer(ZoomDuPlan.deplacer(agrandie, (avant.x - apres.x) / echelle, (avant.y - apres.y) / echelle, cadre))
        }

        awaitEachGesture {
            val pose = awaitFirstDown(requireUnconsumed = false)
            var parti = false
            while (true) {
                val evenement = awaitPointerEvent()
                val doigts = evenement.changes.filter { it.pressed }
                if (doigts.isEmpty()) {
                    val leve = evenement.changes.first()
                    val bref = leve.uptimeMillis - pose.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                    if (!parti && bref && !leve.isConsumed) {
                        leve.consume()
                        val ou: Offset = leve.position
                        toucher(cadrage(vue()).point(ou.x, ou.y))
                    }
                    break
                }
                val plusieurs = doigts.size > 1
                parti = parti || plusieurs || (doigts.first().position - pose.position).getDistance() > viewConfiguration.touchSlop
                if (!parti || (!plusieurs && !ZoomDuPlan.agrandi(vue(), cadre))) continue
                suivre(evenement, plusieurs)
                evenement.changes.forEach { it.consume() }
            }
        }
    }
