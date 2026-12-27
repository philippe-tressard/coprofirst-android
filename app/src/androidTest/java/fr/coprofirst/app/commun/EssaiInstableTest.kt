// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

/** ESSAI JETABLE (#755), retiré avant la fusion : tombe en suite entière, passe rejoué seul. */
class EssaiInstableTest {
    @Test
    fun tombeEnSuitePasseSeul() {
        assertTrue("suite entière", InstrumentationRegistry.getArguments().getString("class").orEmpty().contains("#"))
    }
}
