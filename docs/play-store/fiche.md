<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Google Play : la fiche du magasin

Le texte à coller dans la Play Console (Développer la présence sur le Play Store ›
Fiche principale), en parité avec la fiche de l'App Store (#31). **Philippe** le saisit ;
aucune session ne publie. Les blocs marqués `<!-- champ:… -->` sont lus par
`scripts/test_fiche_play.py`, qui tient les longueurs de Google (30, 80, 4000
caractères) : ne pas changer leur forme. La fiche anglaise, sa traduction servie en en-GB et
en-US, est `fiche-en.md` : les deux changent ensemble (#591).

Ce qui diffère de l'App Store, et pourquoi : la biométrie d'Android au lieu de Face ID ;
la mesure d'audience de la résidence, dite et refusable (la fiche iOS 1.0 dit encore
« aucune mesure d'audience ») ; aucune mention d'un appareil Apple ; la puce Dossiers, qui
ne promet plus de joindre photos et documents (#318) — la fiche de l'App Store porte encore
l'ancienne phrase, jusqu'à coprofirst-ios#343.

## Nom de l'app

<!-- champ:nom -->
```
CoproFirst
```

## Description courte

<!-- champ:courte -->
```
L'application de votre résidence : dossiers, accès, communauté et conseil.
```

## Description complète

<!-- champ:complete -->
```
CoproFirst est l'application de votre résidence. Elle se connecte au site de votre copropriété, installé par elle ou hébergé pour elle, et montre à chacun ce qui le concerne, et rien de plus.

• Fil d'activité : ce qui se passe dans votre résidence, en un coup d'œil.
• Dossiers : signalez une panne et suivez-la jusqu'à sa résolution ; consultez ses photos et ses documents.
• Résidence : le carnet d'entretien, le règlement, les informations utiles.
• Accès : vos lots, badges et télécommandes.
• Communauté : annonces entre voisins, idées, sondages.
• Annuaire, prestataires, FAQ et notifications, si votre résidence les active.
• Conseil syndical : les outils de suivi et de validation réservés à ses membres.

En français ou en anglais : l'application suit la langue de votre appareil, et vous la changez dans votre profil. Ce que publient votre résidence et vos voisins reste dans la langue où ils l'ont écrit.

Pour entrer : saisissez l'adresse de votre résidence, scannez le QR code de votre fiche d'arrivée, ou essayez la démonstration. Votre empreinte ou votre visage peut protéger votre session.

Confidentialité. Ce que vous lisez et écrivez est gardé par votre résidence. Une exception, coupée par défaut : si votre résidence l'active, un dossier « Bug » et vos réponses sont aussi transmis à l'éditeur, sans votre nom, pour corriger le défaut. Aucune publicité, aucun traceur. Comme sur son site, votre résidence compte les pages consultées pour ses statistiques de fréquentation ; vous pouvez le refuser dans votre profil. Les notifications ne contiennent aucune information personnelle : votre téléphone lit le début d'une alerte directement auprès de votre résidence.

CoproFirst est un logiciel libre (AGPL-3.0) : son code est public, celui de cette application aussi.
```

## Autres champs

| Champ (Play Console) | Valeur |
|---|---|
| Catégorie de l'app | Productivité |
| Tags | Productivité, Gestion de propriété (les plus proches que propose la console) |
| Coordonnées — adresse e-mail (affichée sur la fiche) | `contact@coprofirst.fr` : l'adresse publique du site et de la vitrine, la même que sur l'App Store (décision de Philippe, 16/11/2026) |
| Site Web | `https://coprofirst.fr` |
| Règles de confidentialité | `https://coprofirst.fr/confidentialite.html` |
| Prix | gratuit, sans achat intégré |
| Annonces | l'app ne contient **pas** d'annonces |
| Public cible | **18 ans et plus** (des copropriétaires et leurs locataires) |
| Classification du contenu | questionnaire IARC : les utilisateurs **communiquent entre eux** (annonces, messages d'un dossier, commentaires) ; ni violence, ni contenu sexuel, ni jeux d'argent, ni substances ; partage de localisation : **non** |
| Accès à l'app | « Toutes les fonctionnalités nécessitent un compte » : le compte de démonstration de demo.coprofirst.fr, identifiant et mot de passe saisis par Philippe (comme pour la revue d'Apple) |
| Sécurité des données | `docs/play-store/securite-des-donnees.md` |
| Pays | France d'abord ; la liste de l'App Store ensuite, sur décision de Philippe |

## Visuels

| Visuel | Exigence de Google | Source |
|---|---|---|
| Icône | 512 × 512, PNG 32 bits | le logo de CoproFirst, recopié à l'identique (`LicenseRef-CoproFirst-Logo`) |
| Image de présentation | 1024 × 500, PNG ou JPEG | la charte du site, sans recolorer le logo |
| Captures du téléphone | 2 à 8, PNG ou JPEG, côté court ≥ 1080 px recommandé, 9:16 | les écrans de l'app, thème clair, résidence de démonstration |
| Captures de tablette | facultatives ; 7 et 10 pouces | après les lots grand écran (#69) |
| Captures de la montre | au moins 1, format 1:1, côté ≥ 384 px, sans alpha (JPEG) | les écrans de la montre Wear OS, résidence fictive (#615) |

Ils se produisent par l'app elle-même, sur l'émulateur, dans `build/captures-play/` (jamais
versionnés : ils se refont à chaque version) :

```bash
bash scripts/captures-play.sh
```

`icone-512.png`, `presentation-1024x500.png` (fond, texte et teintes de la charte, logo
tel quel), puis les écrans `1-fil.png`, `2-acces.png`, `3-profil.png` en 1080 × 1920,
thème clair, résidence fictive (`CapturesPlay`, comme `LancementCaptures` de l'iOS).

Ceux de la montre viennent de l'émulateur Wear OS de la CI, car le poste n'en a pas. Le test
`CapturesMontre` les produit dans l'artefact `apercu-tuile` du job « Interface montre », qui
contient deux fichiers en 454 × 454 :
- `montre-1-cloche.jpg` : la cloche d'une résidence fictive ;
- `montre-2-telephone.jpg` : ce que la montre montre tant qu'aucune résidence ne l'a reliée (#207).

Pour les récupérer : `gh run download <run> -n apercu-tuile`.

## Notes de version

Le texte de chaque sortie (500 caractères au plus) s'écrit dans
`docs/play-store/notes/<base>.txt`, où `<base>` est `coprofirst.version.base`
(`gradle.properties`) : `0.8.txt` vaut pour les versions 0.8.512, 0.8.513… Le dernier
nombre de la version, celui des commits, ne se connaît qu'après le commit qui écrirait
les notes (#272). Le contrôle avant soumission (`scripts/controle_avant_soumission.py`,
#4) refuse une version sans notes. Une nouvelle base (décision de sortie) appelle de
nouvelles notes. La première : `notes/0.8.txt`.
La fiche existe aussi en anglais : le même texte se tient dans `notes/<base>-en.txt`, à saisir pour en-GB et
en-US dans la même version (500 caractères au plus, que le contrôle ne compte pas encore).
