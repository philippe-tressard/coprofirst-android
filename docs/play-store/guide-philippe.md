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

L'ordre, depuis coprofirst v4.36.0 (#690) : **déclarer, construire, étiqueter, déposer**. Pour le
serveur, une étiquette `v*` de ce dépôt est une version en circulation : posée avant sa déclaration,
elle fait rougir la CI de toutes les PR de coprofirst. Le script la refuse donc.

**1. Choisir le commit**, sur `main`, à la CI verte, notes de version écrites. Le contrôle seul
(`python3 -I scripts/controle_avant_soumission.py`) doit être vert, hors deux lignes attendues avant
la déclaration et la construction : « Déclaration dans coprofirst » et « Manifeste fusionné ».
Corriger après la déclaration changerait le commit, donc l'annonce.
S'il dit des tests « épargnés à la fusion » (#755), la PR les a jugés, pas ce commit exact : lancer le
`gh run rerun …` qu'il imprime, ou prendre le commit que la nuit a jugé.

**2. Déclarer la version** (une session, dans coprofirst). Cette commande imprime le texte à coller,
commit, plancher et greffes compris, puis refuse tant que la version n'est pas déclarée :

```bash
bash scripts/construire-release.sh --verifier
```

Une PR de coprofirst porte l'entrée dans `EN_CIRCULATION`, le contrat figé et ses greffes
(`--figer-greffes`), puis l'`Annonce` dans `api/app/contrat/annonces.py` : app, étiquette, commit
**entier**, jour. Elle compte une fois arrivée sur la branche `main` de coprofirst.

**3. Construire et étiqueter ce même commit**, sous 14 jours : passé ce délai, l'annonce échue fait
rougir la CI de coprofirst. Si `main` a avancé entre-temps, extraire d'abord le commit annoncé
(`git switch --detach <commit>`, et `git switch main` à la fin). Pour soumettre un autre commit,
corriger d'abord l'annonce. Dans le clone, et non sur une copie de travail, une seule commande (rien
n'est envoyé) :

```bash
bash scripts/construire-release.sh
```

Elle construit les AAB (et refuse une permission du manifeste fusionné que « Sécurité des
données » ne nomme pas, #327), puis lance elle-même le contrôle, qui rejuge ce build
(`scripts/controle_avant_soumission.py --taguer`). Il refuse au moindre rouge : CI complète
verte sur ce commit (tests d'interface et parcours sombre au plus grand texte compris),
contrat servi en production, fiche, « Sécurité des données », permissions du manifeste
fusionné de cette version, notes de version (`docs/play-store/notes/<base>.txt`, `0.8.txt`),
aucun ticket `bloque-soumission` ouvert, version déclarée dans coprofirst pour ce commit et ce
plancher (`scripts/declaration_serveur.py`, relue juste avant l'étiquette). Tout vert, il pose et pousse le tag `v<version>` ;
sinon — rouge, ou INCONNU (réseau, `gh`) — les AAB sont retirés (`scripts/pret-a-envoyer.sh`,
#322), comme à toute autre sortie non verte (build, manifeste, signal : le script retire les AAB
dès qu'il s'arrête sans avoir tout contrôlé, #643) : n'existent à la fin que des AAB contrôlés, à
envoyer. Le commit et la version sont épinglés avant le build : si une autre session avance `main` dans
le clone pendant le build, le script refuse (« HEAD a bougé ») et retire les AAB — relancer. Lever la cause, puis relancer la
commande. Un tag posé mais pas poussé (le rapport le dit) : `git tag -d v<version>`, puis relancer. Le rapport (`build/controle-soumission.md`) se colle dans la note
de publication.

Une étiquette `v*` (`git tag -l 'v*'`, chacune posée par un contrôle vert, sur le commit
envoyé) dit **contrôlée et soumise**, jamais en ligne : restent l'envoi de l'AAB, l'examen
de Google et la mise à disposition sur la piste. Ce qui est servi se constate dans la Play
Console (§4, **Constater la publication**) ; aucun script de ce dépôt ne le lit encore (#410).

**4. Déposer l'AAB** dans la Play Console : le geste de Philippe (§4). Une version déclarée puis
abandonnée se retire de coprofirst (entrée, contrat figé, annonce) avant l'échéance.

**Si Google refuse la version en examen** : le correctif part de son **étiquette** (`v0.8.400` pour la
0.8.400), jamais de `main`, qui porte déjà la suite — la soumettre à la place enverrait des nouveautés que
personne n'a acceptées. Marche écrite le 28/12/2026, jamais jouée :

1. Pousser une branche de sortie posée sur l'étiquette : `git switch -c sortie/0.8.400 v0.8.400`.
2. Le correctif sur sa propre branche, partie de là, et sa PR **vers `sortie/0.8.400`** : la CI juge alors le
   code exact qui partira. Vers `main`, elle jugerait le correctif mêlé à la suite.
3. Reprendre ce même commit dans `main` par une **fusion ordinaire** (`gh pr merge --merge`, pas `--squash`) :
   `construire-release.sh` et le contrôle refusent un commit absent d'`origin/main`, et `main` garde le correctif.
4. Déclarer puis construire ce commit (points 2 et 3 ci-dessus, `git switch --detach <commit>`). Son numéro suit
   celui de l'étiquette (0.8.401 pour un commit de plus) et reste sous celui de `main`.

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
3. **Trois liens, dans l'ordre, pour chaque testeur** : celui du **groupe**, puis le **lien
   d'inscription** (« Rejoindre sur le Web », donné par la piste), puis celui de la **fiche**
   (`https://play.google.com/store/apps/details?id=` suivi de l'identifiant de l'app). Google
   compte les **inscrits**, pas les installations : un membre du groupe a installé l'app par la
   fiche seule (constaté le 25/11/2026), et la console ne dit pas, testeur par testeur, s'il
   compte parmi les inscrits — l'inscription est donc une étape pour tous (#387, tranché le
   20/12/2026). Un réseau d'entreprise peut refuser le lien d'inscription (constaté le
   25/11/2026) : il s'ouvre alors sur le téléphone, hors de ce réseau. En test fermé, l'app
   n'apparaît **jamais dans la recherche** du Play Store, elle ne s'ouvre que par le lien de la
   fiche (constaté le 20/11/2026). Le message prêt à copier :
   `docs/play-store/invitation-testeurs.md`.
4. Envoyer la version en examen (la première passe par l'examen de Google, quelques
   jours).
5. **Constater la publication** (#410) : Tests › **Test fermé** › la piste › onglet des
   versions. La version y porte le code (`versionCode`) et le nom de l'étiquette (`0.8.N`
   pour `v0.8.N`), et son état dit « **Disponible pour certains testeurs** », plus « en
   cours d'examen » ; la Vue d'ensemble de la publication dit « **Aucune modification non
   publiée** » (libellés lus le 19/12/2026). Noter la date : les 14 jours ne courent qu'à partir d'elle. Tant que ce constat manque, la version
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
  tard, après avoir vidé le cache du Play Store). Si rien n'y fait, refaire le lien
  d'inscription du point 3, ouvert sur son téléphone hors d'un réseau d'entreprise : il
  accepte, puis rouvre la fiche.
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
