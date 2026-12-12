# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le `catalogueAnglais` des tests des générateurs (#474), écrit une fois pour tous.

`RECOPIE` donne à chaque texte français sa propre traduction : le libellé sort tel quel
(`chaine`), et les cas d'une table s'écrivent sans dresser de catalogue. La traduction elle-même
se teste à part, avec un vrai catalogue (`test_generer_tables.py`, `Traduction`).
"""


class _Recopie(dict):
    """Un dictionnaire qui rend chaque clé comme sa propre valeur."""

    def get(self, cle, defaut=None):
        return cle


RECOPIE = {"source": "test", "valeur": _Recopie()}
