<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Google Play : le chemin de Philippe, du compte à la production

**Décision du 16/11/2026** : compte développeur **personnel**, puis **test fermé avec 12
copropriétaires pendant 14 jours**, puis la production — le même jour qu'une version iOS
si l'occasion se présente, sans l'attendre (décision du 18/11/2026, #12).
Chaque étape ci-dessous est un geste de Philippe ; ce dépôt prépare le reste. Les règles
de Google changent : relire son aide (« Exigences de test pour les nouveaux comptes de
développeur personnels ») au moment de chaque étape.

## 1. Le compte (une fois, ~1 h, puis quelques jours de vérification)

1. D'abord, sur le compte Google dédié à CoproFirst (créé le 16/11/2026) :
   **activer la validation en deux étapes**, avant toute inscription. Son adresse
   ne sert qu'à se connecter à la console et ne s'écrit pas dans ce dépôt.
2. <https://play.google.com/console/signup> avec **ce compte** ; type
   **« Pour vous-même »** (personnel) ; frais d'inscription uniques (25 $). Le contact
   affiché sur la fiche est une autre adresse, celle du site (`fiche.md`, « Coordonnées »).
3. **Vérifications d'identité** demandées par Google : pièce d'identité officielle, nom
   et adresse identiques à ceux de la pièce, adresse e-mail et téléphone de contact
   vérifiés, et un **appareil Android** : l'app Play Console installée, avec le même
   compte, pour vérifier l'accès à un vrai téléphone.
4. Nom du développeur affiché sur la fiche : **« Philippe TRESSARD »**, comme la fiche
   de l'App Store — un seul vendeur sur les deux magasins.
5. **Statut de professionnel** (règlement européen sur les services numériques) :
   **non professionnel** tant que CoproFirst ne rapporte rien (ni vente, ni abonnement,
   ni publicité). Se déclarer professionnel rend l'adresse et le téléphone **publics**
   sur la fiche.
6. Le téléphone de contact ne se valide (SMS ou appel) qu'**après** l'approbation de
   l'identité : le bouton reste grisé jusque-là.

Compte validé le 17/11/2026.

## 2. L'app dans la console

1. Créer l'app :
   - nom **CoproFirst**, langue par défaut **Français (France) – fr-FR**, appli,
     **sans frais** ;
   - **nom du package `fr.coprofirst.app`**, demandé dès la création et **définitif** :
     c'est l'`applicationId` du build (`build.gradle.kts`, téléphone et montre) ;
   - **protection automatique : Désactiver**. Elle ajoute au binaire du code fermé de
     Google, hors des deux bibliothèques que permet `LicenseRef-CoproFirst-Magasins`
     (point 4), et une restriction de redistribution que nous choisirions — le point 3c
     l'interdit. Elle ajouterait aussi des échanges avec Google à déclarer dans
     « Sécurité des données » ;
   - déclarations : règlement du programme, **Signature d'application Play** (Google
     garde la clé de l'app) et lois américaines sur l'exportation.
2. À la première version : la clé de téléversement
   (`docs/signature-android.md` : la créer au poste, puis
   `bash scripts/construire-release.sh`).
3. Remplir « Contenu de l'app » : `docs/play-store/securite-des-donnees.md` (§5) et
   `docs/play-store/fiche.md` (règles de confidentialité, annonces, public cible 18+,
   classification, accès à l'app par le compte de démonstration).
4. Fiche principale : `docs/play-store/fiche.md` (textes, visuels) ; en-GB et en-US :
   `docs/play-store/fiche-en.md`, le même texte dans les deux.

## Avant CHAQUE envoi d'un AAB : le contrôle de cohérence (#4)

Sur le commit exact à soumettre, poussé sur `main`, dans le clone, et non sur une
copie de travail, une seule commande (rien n'est envoyé) :

```bash
bash scripts/construire-release.sh
```

Elle construit les AAB (et refuse une permission du manifeste fusionné que « Sécurité des
données » ne nomme pas, #327), puis lance elle-même le contrôle, qui rejuge ce build
(`scripts/controle_avant_soumission.py --taguer`). Il refuse au moindre rouge : CI complète
verte sur ce commit (tests d'interface et parcours sombre au plus grand texte compris),
contrat servi en production, fiche, « Sécurité des données », permissions du manifeste
fusionné de cette version, notes de version (`docs/play-store/notes/<base>.txt`, `0.8.txt`),
aucun ticket `bloque-soumission` ouvert. Tout vert, il pose et pousse le tag `v<version>` ;
sinon — rouge, ou INCONNU (réseau, `gh`) — les AAB sont retirés (`scripts/pret-a-envoyer.sh`,
#322) : n'existent à la fin que des AAB contrôlés, à envoyer. Lever la cause, puis relancer la
commande. Un tag posé mais pas poussé (le rapport le dit) : `git tag -d v<version>`, puis relancer. Le rapport (`build/controle-soumission.md`) se colle dans la note
de publication.

Une étiquette `v*` (`git tag -l 'v*'`, chacune posée par un contrôle vert, sur le commit
envoyé) dit **contrôlée et soumise**, jamais en ligne : restent l'envoi de l'AAB, l'examen
de Google et la mise à disposition sur la piste. Ce qui est servi se constate dans la Play
Console (§4, **Constater la publication**) ; aucun script de ce dépôt ne le lit encore (#410).

**Après le tag, la déclaration au serveur (#332).** Le rapport se termine par la ligne
« → À déclarer dans philippe-tressard/coprofirst : contrat figé de coprofirst-android
`<version>` au plancher `<vX.Y.Z>` ». Pour le serveur, une version envoyée sur la piste de test
fermé est en circulation. La CI du serveur (`check_versions_en_circulation.py`) lit les tags
`v*` de ce dépôt : tant que la
version n'a pas son entrée en circulation et son contrat figé, toute PR du serveur rougit.
Ouvrir ce ticket dans coprofirst (ou le confier à une session) le jour même de l'envoi.

## 3. D'abord pour soi : le test interne (facultatif, sans attente)

Tests › **Test interne** : jusqu'à 100 testeurs, aucun examen de Google, en ligne en
quelques minutes. Utile pour vérifier l'AAB sur son propre téléphone avant d'inviter.

## 4. Le test fermé : 12 copropriétaires, 14 jours

C'est la condition des nouveaux comptes personnels pour obtenir la production.

1. Tests › **Test fermé** › créer une piste ; y téléverser l'AAB.
2. **Les testeurs** : le plus simple est un **groupe Google** (par exemple « CoproFirst –
   testeurs Android ») : chaque copropriétaire le rejoint lui-même, et la liste se tient
   sans retaper d'adresses. Sinon, une liste d'adresses e-mail saisie dans la console.
   Dans tous les cas, l'adresse est celle du **compte Google du téléphone** du testeur.
   Réglages du groupe : **Qui peut voir le groupe** = « Tous les internautes » — sur
   « Membres du groupe », un nouveau venu ne voit que « Contenu indisponible » et ne peut pas
   rejoindre (constaté le 20/11/2026) ; **Qui peut rejoindre** = « Tous les internautes
   peuvent rejoindre le groupe » (aucune approbation à donner) ; conversations, publication
   et membres : « Gestionnaires de groupe », pour que personne ne voie les adresses des autres.
3. **Deux liens suffisent à un testeur** : celui du **groupe**, puis celui de la **fiche**
   (`https://play.google.com/store/apps/details?id=` suivi de l'identifiant de l'app). Un
   membre du groupe qui n'avait jamais ouvert le lien d'inscription a installé l'app par la
   fiche seule (constaté le 25/11/2026). En test fermé, l'app n'apparaît **jamais dans la
   recherche** du Play Store, elle ne s'ouvre que par ce lien (constaté le 20/11/2026).
   Le **lien d'inscription** (« Rejoindre sur le Web »), donné par la piste, reste le
   recours d'un testeur à qui la fiche répond « Élément introuvable ». Un réseau
   d'entreprise peut le refuser (constaté le 25/11/2026) : il s'ouvre alors sur le
   téléphone, hors de ce réseau. Le message prêt à copier :
   `docs/play-store/invitation-testeurs.md`.

   Ce qui n'est pas constaté : qu'un testeur entré par la fiche seule **compte parmi les
   inscrits** — c'est ce nombre que Google exige, pas celui des installations. D'ici là
   (#387), lire dans la console le nombre de testeurs inscrits après chaque arrivée : s'il
   ne monte pas, le lien d'inscription redevient une étape pour tous.
4. Envoyer la version en examen (la première passe par l'examen de Google, quelques
   jours).
5. **Constater la publication** (#410) : Tests › **Test fermé** › la piste › onglet des
   versions. La version y porte le code (`versionCode`) et le nom de l'étiquette (`0.8.N`
   pour `v0.8.N`), et son état dit qu'elle est **disponible pour les testeurs**, plus « en
   cours d'examen » ; la Vue d'ensemble de la publication n'a plus de modification en
   attente (libellés à confirmer à la première lecture). Noter la date : les 14 jours ne courent qu'à partir d'elle. Tant que ce constat manque, la version
   n'est pas en ligne, quoi que dise l'étiquette — le dire nommément à Claude (« la piste de
   test fermé sert 0.8.N depuis le JJ/MM ») plutôt que « c'est envoyé ».

**Ce qui compte pour les 14 jours** :

- au moins **12 testeurs inscrits** (« opt-in ») **en continu** pendant **14 jours** ;
  un testeur qui se désinscrit fait retomber le compte : inviter **15 à 18 personnes**
  donne de la marge ;
- les jours ne courent qu'une fois la version du test fermé **publiée** sur la piste ;
- les testeurs doivent **installer** l'app par le lien et s'en **servir** : Google le
  demande dans la candidature à la production ;
- noter les retours (ce qui marche, ce qui manque) : la candidature les demande.

**Si un testeur bloque** :

- « Contenu indisponible » sur la page du groupe : le réglage « Qui peut voir le groupe »
  ci-dessus ; à défaut, l'ajouter soi-même (Membres › Ajouter des membres › « Ajouter
  directement »).
- « Élément introuvable » sur la fiche : dans le Play Store, le compte actif (pastille en
  haut à droite) n'est pas celui du groupe ; ou le pays de son compte Play n'est pas dans
  les pays de la piste ; ou son arrivée est trop récente (réessayer une à deux heures plus
  tard, après avoir vidé le cache du Play Store). Si rien n'y fait, le lien d'inscription du
  point 3, ouvert sur son téléphone hors d'un réseau d'entreprise : il accepte, puis rouvre
  la fiche.
- Le compte CoproFirst n'est pas validé : la validation des inscriptions sur une résidence
  reste manuelle (Espace CS › Comptes en attente) — elle ne compte pas pour Google. Un
  testeur hors de la résidence passe par la démo.

## 5. La production

Tableau de bord › **Demander l'accès à la production** : un questionnaire sur le test
(comment les testeurs ont été recrutés, ce qu'ils ont remonté, ce qui a changé). Google
répond en quelques jours. Puis : production, **France** d'abord ; si une version iOS est
prête au même moment, les sortir ensemble est une opportunité, pas une obligation (#12 ;
#4 : contrôle de cohérence et tag de version).

## Ce que ce dépôt a préparé

| Pièce | Où |
|---|---|
| AAB signé, Play App Signing | `docs/signature-android.md`, `scripts/construire-release.sh` |
| Sécurité des données | `docs/play-store/securite-des-donnees.md` |
| Fiche du magasin | `docs/play-store/fiche.md`, en anglais `docs/play-store/fiche-en.md` |
| Invitation des testeurs | `docs/play-store/invitation-testeurs.md` |
