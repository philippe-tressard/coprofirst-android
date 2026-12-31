#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tables de l'Espace conseil syndical (#24), générées au build depuis
`contrat/tables-clients.json` — comme l'iOS (`Fonctions/EspaceCS/Genere/`).

Le contrat d'API ne sert que des CODES : les libellés et les teintes vivent dans le front
du site, qui les publie dans `tables-clients.json` :

- `verdictsReleve` (`VERDICTS_RELEVE`, ce que la relève a fait d'un courriel), teinté par
  `teinteDuTon` ;
- `classesReleve` (`CLASSES_RELEVE`, ce que le conseil a fait d'un courriel à classer), teinté de même ;
- `formatsAffiche` (`AH_FORMATS`, le format d'une annonce du hall) ;
- `civilites` (`CIVILITES`, une fiche de l'annuaire) ;
- `typesLien` (`TYPES_LIEN`, le lien d'un compte à un lot, filtre des fiches) ;
- `teinteAge`, `modesSuivi`, `etatsVisite`, `motifsEvolution`, `motifEvolutionParDefaut`
  (le reporting) ;
- `tranchesRepartition` (`BarresCroisees.svelte`) : la couleur de chaque tranche, en
  JETONS de la charte (`serie-1` → `serie1` de `Couleurs`) — deux jetons, des hachures.

Une table qui change de forme, ou un jeton que la charte ne publie pas : la génération
s'arrête.

Usage : generer_tables_espace_cs.py <tables-clients.json> <dossier de sortie>
"""

from __future__ import annotations

import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from generer_charte import propriete  # noqa: E402
from generer_tables import SELON, TableInattendue, chaine, libelles, sans_picto, teintes  # noqa: E402
from tables_communes import lancer  # noqa: E402

PAQUET = "fr.coprofirst.app.fonctions.espacecs"


def valeur(tables: dict, nom: str):
    v = tables.get(nom, {}).get("valeur")
    if v is None:
        raise TableInattendue(f"{nom} absente")
    return v


def texte(v, table: str) -> str:
    if not isinstance(v, str) or not v:
        raise TableInattendue(f"{table} : valeur inattendue ({v!r})")
    return v


def table_de(tables: dict, nom: str) -> dict:
    v = valeur(tables, nom)
    if not isinstance(v, dict) or not v:
        raise TableInattendue(f"{nom} n'est pas une table")
    return v


def liste_de(tables: dict, nom: str) -> list:
    v = valeur(tables, nom)
    if not isinstance(v, list) or not v:
        raise TableInattendue(f"{nom} n'est pas une liste")
    return v


def verdicts(tables: dict, nom: str = "verdictsReleve") -> list[tuple[str, str, str]]:
    libelle = libelles(tables)
    tons = table_de(tables, "teinteDuTon")
    sortie = []
    for code, v in table_de(tables, nom).items():
        if not isinstance(v, dict):
            raise TableInattendue(f"{nom} : {code}")
        ton = texte(v.get("ton"), nom)
        if ton not in tons:
            raise TableInattendue(f"{nom} : ton inconnu {ton}")
        sortie.append((code, libelle(texte(v.get("libelle"), nom), nom), texte(tons[ton], "teinteDuTon")))
    return sortie


def jetons_publies(tables: dict) -> set[str]:
    return {k[2:] for k in table_de(tables, "jetonsCharte") if k.startswith("--")}


def tranches(tables: dict) -> list[tuple[str, list[str]]]:
    connus = jetons_publies(tables)
    sortie = []
    for code, v in table_de(tables, "tranchesRepartition").items():
        fond = v.get("background") if isinstance(v, dict) else None
        noms = re.findall(r"var\(--([a-z0-9-]+)\)", texte(fond, "tranchesRepartition"))
        if not noms or len(noms) > 2:
            raise TableInattendue(f"tranchesRepartition : {code} sans jeton lisible")
        for n in noms:
            if n not in connus:
                raise TableInattendue(f"tranchesRepartition : jeton --{n} absent de la charte")
        sortie.append((code, [propriete(n) for n in noms]))
    return sortie


def kotlin(tables: dict, source: str) -> str:
    # Les libellés affichés passent par `libelle` (#474) ; les civilités s'affichent telles que le serveur
    # les enregistre, comme au site (« Mme »), et les teintes ne sont pas des textes.
    libelle = libelles(tables)
    formats = [(texte(f.get("val"), "formatsAffiche"), libelle(texte(f.get("label"), "formatsAffiche"), "formatsAffiche"))
               for f in liste_de(tables, "formatsAffiche")]
    civilites = [texte(c, "civilites") for c in liste_de(tables, "civilites")]
    liens = [(texte(t.get("value"), "typesLien"), libelle(texte(t.get("libelle"), "typesLien"), "typesLien"))
             for t in liste_de(tables, "typesLien")]
    ages = [(c, chaine(texte(b, "teinteAge"))) for c, b in table_de(tables, "teinteAge").items()]
    modes = [(texte(m.get("valeur"), "modesSuivi"), libelle(texte(m.get("libelle"), "modesSuivi"), "modesSuivi"))
             for m in liste_de(tables, "modesSuivi")]
    visites = [(c, libelle(texte(v.get("libelle"), "etatsVisite"), "etatsVisite", sans_picto), texte(v.get("teinte"), "etatsVisite"))
               for c, v in table_de(tables, "etatsVisite").items()]
    motifs = [(c, libelle(texte(m, "motifsEvolution"), "motifsEvolution")) for c, m in table_de(tables, "motifsEvolution").items()]
    defaut = libelle(texte(valeur(tables, "motifEvolutionParDefaut"), "motifEvolutionParDefaut"), "motifEvolutionParDefaut")

    def paires(nom: str, entrees: list, doc: str, genre: str = "List<Pair<String, String>> get() = listOf(") -> list[str]:
        """`entrees` : (code, expression Kotlin déjà écrite)."""
        return [f"    /** {doc} */", f"    val {nom}: {genre}"] + [
            f"        {chaine(c)} to {l}," for c, l in entrees] + ["    )", ""]

    l = [
        "// GÉNÉRÉ par scripts/generer_tables_espace_cs.py — NE PAS MODIFIER À LA MAIN.",
        f"// Source : {source} (verdictsReleve, classesReleve, teinteDuTon, formatsAffiche, civilites, typesLien, teinteAge,",
        "// modesSuivi, etatsVisite, motifsEvolution, motifEvolutionParDefaut, tranchesRepartition).",
        f"package {PAQUET}",
        "",
        "import androidx.compose.ui.graphics.Color",
        "import fr.coprofirst.app.charte.Couleurs",
        "import fr.coprofirst.app.commun.LibelleTeinte",
        SELON,
        "",
        "/** Ce que le site écrit de l'Espace CS et que le contrat ne sert pas. */",
        "object TablesEspaceCS {",
    ]
    l += teintes("verdicts", verdicts(tables), "Ce que la relève a fait d'un courriel (`VERDICTS_RELEVE`), teinté par son ton.")
    l += teintes("classements", verdicts(tables, "classesReleve"), "Ce que le conseil a fait d'un courriel à classer (`CLASSES_RELEVE`), une fois classé.")
    l += paires("formatsAffiche", formats, "Les formats qu'on peut demander pour une affiche (`AH_FORMATS`) : code → libellé.")
    l += ["    /** Les civilités d'une fiche de l'annuaire, dans l'ordre du site (`CIVILITES`). */",
          "    val civilites: List<String> = listOf(" + ", ".join(chaine(c) for c in civilites) + ")", ""]
    l += paires("typesLien", liens, "Le lien d'un compte à un lot, dans l'ordre du site (`TYPES_LIEN`) : code → libellé.")
    l += paires("teintesAge", ages, "La pastille de l'âge d'une affaire, selon son ancienneté servie (`TEINTE_AGE`).",
                "Map<String, String> = mapOf(")
    l += paires("modesSuivi", modes, "Les modes du Suivi des affaires, dans l'ordre du site (`MODES_SUIVI`).")
    l += teintes("etatsVisite", visites, "L'état d'une visite d'entretien, calculé au serveur (`ETATS_VISITE`).")
    l += paires("motifsEvolution", motifs, "Ce que le signal « a évolué » dit d'une affaire (`MOTIFS_EVOLUTION`).",
                "Map<String, String> get() = mapOf(")
    l += ["    /** Un motif inconnu ou absent (`MOTIF_EVOLUTION_PAR_DEFAUT`). */",
          f"    val MOTIF_EVOLUTION_PAR_DEFAUT: String get() = {defaut}", ""]
    l += ["    /**",
          "     * La couleur de chaque tranche d'une répartition (`BarresCroisees.svelte`), en jetons de",
          "     * la charte : une couleur, un aplat ; deux, des hachures.",
          "     */",
          "    val tranches: Map<String, List<(Couleurs) -> Color>> = mapOf("]
    l += [f"        {chaine(c)} to listOf(" + ", ".join(f"{{ it.{n} }}" for n in noms) + ")," for c, noms in tranches(tables)]
    l += ["    )", "}", ""]
    return "\n".join(l)


if __name__ == "__main__":
    sys.exit(lancer(sys.argv, __doc__, PAQUET, "TablesEspaceCS.kt", kotlin))
