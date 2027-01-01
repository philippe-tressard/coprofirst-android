<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# Google Play : la section « Sécurité des données »

Le pendant de l'étiquette « App Privacy » de l'App Store (coprofirst-ios,
`.claude/skills/publication-app-store/confidentialite.md`) : mêmes choix, mêmes données,
dans la grille de Google (#32). Trois textes disent la même chose (`standards/14` §3 bis,
déclaré = réel) : ce fichier, le formulaire saisi par **Philippe** dans la Play Console
(§5), la politique de confidentialité de <https://coprofirst.fr/confidentialite.html>.

**Ce fichier est lu par un contrôle** : `scripts/verifier_securite_donnees.py`, rejoué par
`scripts/verifier-depot.sh` (pre-commit, CI). Les tableaux précédés d'une marque
`<!-- table:… -->` sont comparés au code et au manifeste, dans les deux sens : un envoi
neuf du client généré, une permission neuve, et le contrôle échoue tant que ce fichier
ne les classe pas. Ne pas reformater ces tableaux.

Les règles de Google changent : relire sa page d'aide sur la section « Sécurité des
données » avant chaque saisie.

## 1. Le choix : déclarer ce qui part vers la résidence

L'app n'envoie rien elle-même à l'éditeur : elle parle au site de **la résidence que l'utilisateur a
choisie**, qui garde ce qu'il y écrit. Comme pour l'App Store, ce dépôt **déclare quand
même** ces données comme collectées (l'éditeur tient lui-même des installations : la
démonstration, sa propre résidence), liées au compte, et **non partagées** : leur envoi à
la résidence est le geste de l'utilisateur, qui en a saisi l'adresse.

**Une exception, coupée par défaut : la remontée des bugs (#704).** Si la résidence active le
service `remontee_bugs` (coprofirst v4.1.0), **son serveur** transmet à l'éditeur un dossier de la
catégorie « Bug » : titre, description, réponses de l'auteur, son rôle, le lien du dossier, une
description des images ; ni son nom, ni son adresse, ni un fichier. Le lien mène au dossier, donc à
son auteur : la donnée est pseudonyme, et Google la veut déclarée. L'éditeur la garde un an dans un
dépôt privé chez GitHub, et un modèle d'Anthropic la lit pour préparer la correction.
Lu dans la page d'aide de Google le 25/12/2026 :
- **finalité** : « Analyses » couvre le diagnostic et la correction des bugs. Elle s'ajoute donc aux
  types que porte ce dossier (`Contenu utilisateur`, `Messages`, et `Autres infos` pour le rôle) ;
- **non partagée** : l'éditeur est l'organisation de la fiche, et GitHub comme Anthropic traitent la
  donnée pour lui. Un prestataire n'est pas un tiers ;
- **coupée par défaut** ne dispense pas : le formulaire vaut pour tous les usages de l'app.

Une seule lecture part ailleurs, et elle n'envoie rien : le texte public de la vitrine,
`https://coprofirst.fr/contenu.json`, relu une fois par lancement (#153) — une requête GET
sans cookie, sans jeton, sans paramètre, qui ne porte aucune donnée de l'utilisateur. Rien
à déclarer dans la grille ; elle est dite ici pour que la fiche reste vraie.

**Une donnée part chez Google, sans contenu : le jeton d'appareil des notifications (#280).**
Les notifications passent par Firebase Cloud Messaging (bibliothèque permise par le point 4
de la licence, rouvert le 18/11/2026, « voie A »). Seules partent vers un téléphone
l'alerte d'une actualité ⚡ urgente (coprofirst v3.120.0) et, pour les membres du conseil syndical et
l'administrateur, celle d'un dossier urgent (coprofirst#4325, #790).
Après « Activer » dans la cloche, et seulement alors, le téléphone obtient de Google un
identifiant d'installation Firebase et un jeton d'appareil (le jeton FCM), et envoie le
jeton à la résidence avec un **abonnement** aléatoire tiré par l'app (`postAppareils`), si
elle dit servir le plancher de l'app (`contrat/plancher.env`, `Installation.sertLePlancher`). Le relais de CoproFirst rend le jeton à Google pour acheminer
chaque notification, qui ne porte qu'un texte fixe et l'abonnement, jamais de donnée
personnelle : le détail se lit ensuite par l'API (garde-fou du projet). Pour l'afficher dans la
notification (#701, contrat 4.17.0), l'app demande à la résidence un **jeton de lecture** propre à ce
téléphone (`postAppareilsAbonnementJetonLecture`), le garde chiffré par une clé du Keystore, et lit avec
lui la dernière alerte ⚡ directement chez elle (`GET /appareils/avertissement`) : Google n'en voit rien,
et rien de plus n'est collecté. À la déconnexion,
l'app retire l'appareil (`deleteAppareilsAbonnement`). Firebase ne s'initialise jamais au
lancement : son initialisation automatique est éteinte et aucune autre bibliothèque
Firebase n'est liée (ni Analytics, ni Crashlytics : `verifier_dependances_google.py`).
Ce dépôt **déclare ce jeton partagé avec Google**, pour l'acheminement seulement. Google
range les transferts à un prestataire qui agit pour le compte de l'app hors du « partage » :
c'est la lecture la plus prudente qui l'emporte ici. Le relais est allumé dans l'app depuis le
20/12/2026 (`RelaisPush.ACTIF`, la version qui suit la 0.8.339), celui de la référence depuis le
22/11/2026 ; une app construite sans configuration Firebase (la CI) n'en fait rien.
Le lien téléphone ↔ montre (Wearable, #207) est allumé depuis le 18/12/2026 (`LiaisonMontre.ACTIF`).
Son premier geste, « Continuer sur le téléphone » (lot 2a), ne fait passer qu'**une adresse
de page de la résidence** (« https://<résidence>/tickets/12 ») de la montre au téléphone
relié, par Google Play services. Elle ne porte aucun contenu de l'alerte. La liaison elle-même
(lot 2b) : à l'ouverture d'une résidence, si une montre joignable porte l'app, le téléphone
demande à la résidence un **jeton de montre** (`postMontres`, renouvelé par
`postMontresMontreIdRenouveler`, retiré par `deleteMontresMontreId` à la déconnexion). Ce
jeton ne lit que la cloche, et il expire au bout de 30 jours (coprofirst#2771). Le téléphone
le transmet à la montre avec l'adresse et le nom de la résidence, par le Data Layer de Google
Play services, que seule une app de même identifiant et de même signature lit. La montre
efface l'élément de données dès qu'elle l'a gardé.
La montre garde le jeton chiffré par une clé du Keystore et ne s'en sert que pour **lire**
la cloche de la résidence (`GET /notifications`, seule lecture que ce jeton ouvre) et pour
poster la **mesure d'audience** de la cloche vue (`postTelemetryCollect`, #434,
coprofirst#3195 : la page `/notifications`, le canal « android », la classe `montre` — les
mêmes `Interactions` que le téléphone, rattachées au compte, refus du Profil compris). Elle ne
mesure que si le téléphone le lui a permis à la liaison : l'installation honore le jeton à la
mesure (contrat 2.19.0) et le compte ne l'a pas refusée. Elle n'envoie rien d'autre.
**Lecture prudente** : Google Play services peut acheminer par ses serveurs, et pas
seulement de proche en proche. Ce dépôt déclare donc ce jeton comme un `ID appareil`
**partagé avec Google**, pour l'acheminement seulement, comme le jeton FCM. Lecture retenue le 17/11/2026
(coordination, #207) : une fiche qui déclare un peu trop ne cause aucun tort, une qui
déclare trop peu expose à un retrait par Google. Philippe peut la revoir en remplissant le
formulaire Play.

⚠️ Lecture prudente, pas un avis juridique ; c'est à Philippe de la retenir. Si une autre
lecture l'emporte, ce fichier et la saisie changent ensemble.

## 2. Ce que l'app demande au système

<!-- table:permissions -->
| Permission (`AndroidManifest.xml`) | À quoi elle sert |
|---|---|
| `android.permission.INTERNET` | parler au site de la résidence, en HTTPS seulement (le clair est refusé par le manifeste) |
| `android.permission.CAMERA` | lire, sur l'appareil, le QR code de la fiche d'arrivée ; cette image ne quitte pas l'appareil. Au conseil syndical et à l'administrateur, photographier une clé ou un matériel de la copropriété (#814) : la photo part à la résidence seule |
| `android.permission.USE_BIOMETRIC` | rouvrir la session gardée au Keystore ; l'app ne reçoit que la réponse du système |
| `android.permission.ACCESS_NETWORK_STATE` | savoir si le réseau est là, pour la consultation hors ligne ; rien ne quitte l'appareil |
| `android.permission.POST_NOTIFICATIONS` | avertir le téléphone de l'alerte d'une actualité urgente (#280) ou, au conseil syndical et à l'administrateur, d'un dossier urgent (#790) ; demandée après « Activer » dans la cloche, jamais au lancement |

Aucune autre : ni localisation, ni contacts, ni stockage partagé. « à venir (#N) » : la permission que le ticket ajoute, refusée
dès qu'elle est demandée — la PR qui l'apporte retire la marque. Ce tableau-là se confronte
au manifeste du dépôt (`verifier_securite_donnees.py`).

Les bibliothèques en ajoutent au manifeste **fusionné** de la release, que
`scripts/verifier_manifeste_fusionne.py` lit après chaque build de la release
(`construire-release.sh`, puis le contrôle avant soumission) : toute permission qui n'est
ni ci-dessus ni ci-dessous y est refusée (#327). Relevé au build du 23/11/2026 :

<!-- table:permissions-bibliotheques -->
| Permission (manifeste fusionné) | Qui l'ajoute, et pourquoi |
|---|---|
| `android.permission.WAKE_LOCK` | Firebase Messaging et WorkManager (téléphone) : traiter un message reçu écran éteint, puis lire l'alerte (#701) ; aucune donnée de plus |
| `com.google.android.c2dm.permission.RECEIVE` | Firebase Messaging (téléphone) : recevoir ses messages ; aucune donnée de plus |
| `fr.coprofirst.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX Core (téléphone et montre) : une permission interne à l'app, de niveau signature, qui protège ses récepteurs ; elle ne donne accès à rien |

Le fournisseur d'initialisation de Firebase (`FirebaseInitProvider`) est retiré du manifeste
fusionné (#280), comme `android.permission.USE_FINGERPRINT`, qu'AndroidX Biometric (apporté par
la connexion par passkey) demande pour une invite que l'app n'appelle pas (#638), et comme `RECEIVE_BOOT_COMPLETED` et `FOREGROUND_SERVICE`,
que WorkManager demande pour des usages que l'app n'a pas (#701).

## 3. Les données, dans la grille de Google

Pour chacune : **collectée** oui, **chiffrée en transit** oui (HTTPS), **partagée** non —
sauf `ID appareil`, partagé avec Google pour l'acheminement des notifications et vers la montre (§1).

| Code (§4) | Case de la Play Console | Ce que c'est | Obligatoire ? | Finalités |
|---|---|---|---|---|
| `Nom` | Informations personnelles › Nom | nom et prénom du profil ; noms d'un annuaire tenu par le conseil ; nom de la personne extérieure à qui un badge du lot (#632), une clé ou un matériel de la copropriété (#814) est confié ; nom de qui a remis un badge demandé (#812) ; ancien copropriétaire et nom de l'interphone d'une arrivée déclarée (#737, facultatifs) | obligatoire | Fonctionnement de l'app, Gestion du compte |
| `E-mail` | Informations personnelles › Adresse e-mail | le courriel de connexion ; celui d'un annuaire ou d'une personne extérieure (#632, #814, facultatif) | obligatoire | Fonctionnement de l'app, Gestion du compte |
| `Téléphone` | Informations personnelles › Numéro de téléphone | le téléphone du profil ; celui d'un annuaire ou d'une personne extérieure (#632, #814) | facultatif | Fonctionnement de l'app |
| `ID utilisateur` | Informations personnelles › ID utilisateur | le compte et sa session (cookies posés par la résidence) | obligatoire | Fonctionnement de l'app, Gestion du compte |
| `Autres infos` | Informations personnelles › Autres informations | mot de passe, preuve d'une passkey (signée par l'appareil, sans la clé, #638 ; ou le code à usage unique que le navigateur rapporte, #698), société, fonction (celle d'une personne extérieure à qui un badge, une clé ou un matériel est confié, #632, #814), statut et bâtiment demandés, réglages du compte, rôles donnés par un administrateur, réponses facultatives sur une arrivée ou un achat (date, biens, achat à plusieurs, #737) | obligatoire | Fonctionnement de l'app, Gestion du compte, Analyses |
| `Photos` | Photos et vidéos › Photos | la photo de profil que la personne choisit elle-même dans le sélecteur du système (aucune permission) ; toute personne qui a un compte dans la résidence peut la voir (#798). Celles d'une clé ou d'un matériel de la copropriété, que le conseil syndical ou l'administrateur prend ou choisit, lues par eux seuls (#814). L'app ne reçoit aucune autre image ; chacune est réduite et réécrite sur l'appareil avant de partir, sans lieu, date ni modèle | facultatif | Fonctionnement de l'app, Gestion du compte |
| `Messages` | Messages › Autres messages dans l'application | les messages d'une affaire | facultatif | Fonctionnement de l'app, Analyses |
| `Contenu utilisateur` | Activité dans les applications › Autre contenu généré par l'utilisateur | affaires, annonces, idées, avis, votes, commentaires, questions, demandes de badge et leur traitement par le conseil (codes, prix, commentaires, #812), fiches des clés et du matériel de la copropriété (#814) | facultatif | Fonctionnement de l'app, Analyses |
| `Interactions` | Activité dans les applications › Interactions avec l'application | les écrans vus, sous le chemin de la page équivalente du site, le canal « android » et la classe de l'appareil (téléphone, tablette, TV, montre, voiture, ordinateur ; ni modèle, ni version du système, ni identifiant, #77) : la mesure d'audience de la résidence, rattachée au compte s'il répond « Oui, avec mon nom » ; comptée par jour sans lui s'il répond « Non, anonyme » (#769) ; **jamais** s'il a refusé avant ce texte | facultatif | Analyses |
| `ID appareil` | Identifiants de l'appareil ou autres | le jeton d'appareil des notifications (FCM), l'identifiant d'installation Firebase et l'abonnement (#280), seulement après « Activer », relais allumé (`RelaisPush.ACTIF`) ; le jeton de la montre Wear OS reliée et son identifiant (#207), seulement si une montre porte l'app (liaison allumée, `LiaisonMontre.ACTIF`) ; **partagés avec Google** (Firebase Cloud Messaging, Data Layer de Wear OS), pour l'acheminement seulement, sans contenu | facultatif | Fonctionnement de l'app |

**Non cochées** : localisation, informations financières, santé, vidéos,
fichiers, agenda, contacts, historique de navigation, applications installées, journaux de
plantage, diagnostics. L'app n'en lit ni n'en envoie. Le terme d'une recherche part à la
résidence pour y répondre, qui ne le garde pas : pas d'« Historique des recherches dans
l'application » (même choix que l'iOS). Le prix d'un badge que le conseil fait facturer par le syndic (#812) est classé
`Contenu utilisateur`, pas « informations financières » : ni moyen de paiement, ni solde, ni achat de la personne. Lecture à valider par Philippe (#704).

**Suppression** : l'utilisateur supprime son compte dans l'app (Profil › Supprimer mon compte, #21) :
l'effacement est immédiat (#772). La raison et le commentaire, facultatifs, vont au gestionnaire du site, sans le nom.

## 4. Chaque envoi, classé

Toutes les écritures du client généré que l'app appelle (`post`, `patch`, `put`,
`delete`), et les données que chacune porte (« — » : un geste sur un objet existant, sans
donnée saisie). « à venir (#N) » : un envoi que le ticket ajoute, prêt d'avance ; le
contrôle le refuse dès que l'envoi existe — la PR qui l'apporte retire la marque.

<!-- table:envois -->
| Envoi | Données |
|---|---|
| `postAuthLogin` | `E-mail` `ID utilisateur` `Autres infos` |
| `postAuthLogout` | — |
| `postAuthRefresh` | `ID utilisateur` |
| `postAuthPasskeysConnexionDefi` | — |
| `postAuthPasskeysConnexion` | `ID utilisateur` `Autres infos` |
| `postAuthAppSession` | `Autres infos` |
| `postAuthChangePassword` | `Autres infos` |
| `postAuthMotDePasseOublie` | `E-mail` |
| `postAuthMoyensDEntreeRevue` | `Autres infos` |
| `patchAuthMe` | `Nom` `E-mail` `Téléphone` `Autres infos` |
| `postUploadsAvatar` | `Photos` |
| `deleteUploadsAvatar` | — |
| `putAuthMonArrivee` | `Nom` `Autres infos` |
| `postAuthMeDemandeModification` | `Autres infos` |
| `postAuthDemandeSuppression` | `Autres infos` |
| `deleteAuthDemandeSuppression` | — |
| `patchAuthMeOptOutTelemetrie` | `Autres infos` |
| `postAuthQuestionMesureFermer` | — |
| `postAuthQuestionMesurePlusTard` | — |
| `deleteAuthMeTelemetrie` | — |
| `postTelemetryCollect` | `Interactions` |
| `postAppareils` | `ID appareil` |
| `postAppareilsAbonnementJetonLecture` | `ID appareil` |
| `deleteAppareilsAbonnement` | `ID appareil` |
| `postMontres` | `ID appareil` |
| `postMontresMontreIdRenouveler` | `ID appareil` |
| `deleteMontresMontreId` | — |
| `postTickets` | `Contenu utilisateur` |
| `patchTicketsTicketId` | `Contenu utilisateur` |
| `postTicketsTicketIdEvolutions` | `Contenu utilisateur` |
| `patchTicketsTicketIdEvolutionsEvolId` | `Contenu utilisateur` |
| `deleteTicketsTicketIdEvolutionsEvolId` | — |
| `postTicketsTicketIdMessages` | `Messages` |
| `patchTicketsTicketIdMessagesMsgId` | `Messages` |
| `deleteTicketsTicketIdMessagesMsgId` | — |
| `postTicketsTicketIdReclassement` | — |
| `postSignalements` | `Contenu utilisateur` |
| `postMasquages` | `Contenu utilisateur` |
| `deleteMasquagesAuteurId` | — |
| `postPerimetresLibelle` | `Contenu utilisateur` |
| `postLecturesApercu` | `Contenu utilisateur` |
| `postNomsAffiche` | `Nom` |
| `postReglementQuestions` | `Contenu utilisateur` |
| `postAnnonces` | `Contenu utilisateur` |
| `patchAnnoncesAnnonceIdStatut` | — |
| `deleteAnnoncesAnnonceId` | — |
| `postAnnoncesCibleIdReponses` | `Contenu utilisateur` |
| `deleteAnnoncesCibleIdReponsesRepId` | — |
| `postAnnoncesHall` | `Contenu utilisateur` |
| `patchAnnoncesHallAnnonceId` | — |
| `deleteAnnoncesHallAnnonceId` | — |
| `postAnnoncesHallAnnonceIdRenvoyerEmail` | — |
| `postTelevisions` | `Contenu utilisateur` |
| `deleteTelevisionsTelevisionId` | — |
| `postIdees` | `Contenu utilisateur` |
| `postIdeesIdeeIdVoter` | `Contenu utilisateur` |
| `postIdeesCibleIdReponses` | `Contenu utilisateur` |
| `deleteIdeesCibleIdReponsesRepId` | — |
| `postAvis` | `Contenu utilisateur` |
| `patchAvisAvisId` | `Contenu utilisateur` |
| `patchAvisAvisIdArchivage` | — |
| `postSondagesSondageIdVoter` | `Contenu utilisateur` |
| `postSondagesSondageIdCommenter` | `Contenu utilisateur` |
| `deleteSondagesSondageIdCommentairesCommentaireId` | — |
| `postAccesCommandes` | `Contenu utilisateur` |
| `postAccesDeclarerBadge` | `Contenu utilisateur` |
| `postAccesMesCommandesCommandeIdListeVerifiee` | — |
| `postAccesDemandes` | `Contenu utilisateur` |
| `deleteAccesDemandesDemandeId` | — |
| `postAccesDemandesDemandeIdAncien` | — |
| `postAccesDemandesDemandeIdCodes` | `Contenu utilisateur` |
| `postAccesDemandesDemandeIdAffectation` | — |
| `postAccesDemandesDemandeIdSite` | — |
| `postAccesDemandesDemandeIdRemise` | `Nom` `Contenu utilisateur` |
| `postAccesDemandesDemandeIdFacturation` | `Contenu utilisateur` |
| `postAccesDemandesDemandeIdRefus` | `Contenu utilisateur` |
| `putAccesDemandesDemandeIdCommentaire` | `Contenu utilisateur` |
| `postAccesDemandesDemandeIdListe` | — |
| `postAccesStock` | `Contenu utilisateur` |
| `postAccesStockEnvoi` | — |
| `patchAccesTelecommandesTcIdPerdu` | — |
| `patchAccesVigiksVigikIdPerdu` | — |
| `postBailleurBauxBailIdRecupererAcces` | — |
| `postBailleurBauxBailIdTransfererAcces` | — |
| `postBailleurMesLotsLouesLotIdRendre` | `Contenu utilisateur` |
| `postBailleurLotsLotIdLocatairesLocataireIdRetirer` | `Contenu utilisateur` |
| `postBailleurBauxBailIdCommentaires` | `Contenu utilisateur` |
| `postBailleurMesLocationsBailIdCommentaires` | `Contenu utilisateur` |
| `postBailleurArrivantsBailIdCommentaires` | `Contenu utilisateur` |
| `postBailleurArrivants` | `Nom` `E-mail` `Téléphone` `Contenu utilisateur` |
| `patchBailleurArrivantsBailId` | `Nom` `E-mail` `Téléphone` `Contenu utilisateur` |
| `postBailleurArrivantsBailIdTerminer` | — |
| `postBailleurArrivantsBailIdAnnulerSortie` | — |
| `postBailleurArrivantsBailIdRemettreAcces` | — |
| `postBailleurArrivantsBailIdRendreAcces` | — |
| `postBailleurArrivantsBailIdBienvenue` | — |
| `putAccesTypeCleObjetIdPersonneExterieure` | `Nom` `E-mail` `Téléphone` `Autres infos` |
| `postAccesAdminTypeCle` | `Nom` `E-mail` `Téléphone` `Contenu utilisateur` `Autres infos` |
| `patchAccesAdminTypeCleObjetId` | `Nom` `E-mail` `Téléphone` `Contenu utilisateur` `Autres infos` |
| `postMateriel` | `Contenu utilisateur` |
| `patchMaterielObjetId` | `Contenu utilisateur` |
| `patchMaterielObjetIdArchivage` | — |
| `deleteMaterielObjetId` | — |
| `postMaterielObjetIdPhotos` | `Photos` |
| `postMaterielObjetIdPrendre` | — |
| `postMaterielObjetIdConfier` | `Nom` `E-mail` `Téléphone` `Autres infos` |
| `patchMaterielPretsDetentionId` | — |
| `postMaterielPretsDetentionIdRendre` | — |
| `postMaterielObjetIdConsommer` | — |
| `postMaterielObjetIdReapprovisionner` | — |
| `postMaterielObjetIdVu` | — |
| `postMaterielObjetIdPerdre` | — |
| `postMaterielObjetIdRetrouver` | — |
| `postUploadsFichier` | `Photos` |
| `deleteAccesTypeCleObjetIdPersonneExterieure` | — |
| `deleteAccesAdminTypeCleObjetId` | — |
| `postDelegations` | `Contenu utilisateur` |
| `postDelegationsDelegationIdAccepter` | — |
| `postDelegationsDelegationIdRevoquer` | — |
| `patchNotificationsNotifIdLue` | — |
| `deleteNotificationsNotifId` | — |
| `postNotificationsToutMarquerLu` | — |
| `postNotificationsSupprimerLues` | — |
| `postNotificationsSupprimerSelection` | — |
| `postAdminComptesUserIdTraiter` | `Autres infos` |
| `postAdminDemandesProfilDemandeIdTraiter` | `Autres infos` |
| `postAdminCommandesAccesCmdIdTraiter` | — |
| `patchAdminUtilisateursUserId` | — |
| `postAdminUtilisateursUserIdAjouterRole` | `Autres infos` |
| `postAdminUtilisateursUserIdRetirerRole` | `Autres infos` |
| `postAdminUtilisateursUserIdAutoMatch` | — |
| `postAdminSecondsLocatairesDepart` | — |
| `postAdminSecondsLocatairesMemeFoyer` | — |
| `postAdminUtilisateursUserIdAccueilArrivant` | `Contenu utilisateur` |
| `putAdminUtilisateursUtilisateurIdArrivee` | `Nom` `Autres infos` |
| `postAdminUtilisateursUtilisateurIdArriveeTraiter` | — |
| `postAdminUtilisateursUtilisateurIdLotsDuNomConfirmer` | — |
| `postAdminUtilisateursUtilisateurIdSocieteConfirmer` | — |
| `patchAdminUtilisateursUserIdBanCommunaute` | `Autres infos` |
| `deleteAdminUtilisateursUserId` | — |
| `postPrestatairesNotations` | `Contenu utilisateur` |
| `patchPrestatairesNotationsNId` | `Contenu utilisateur` |
| `deletePrestatairesNotationsNId` | — |
| `putAdminAnnuaireCs` | `Nom` `E-mail` `Téléphone` |
| `putAdminAnnuaireSyndic` | `Nom` `E-mail` `Téléphone` |

## 5. À saisir dans la Play Console (Philippe)

Play Console › l'app › Règles et programmes › Contenu de l'app › **Sécurité des données**.
Les libellés peuvent avoir changé.

| Question | Réponse |
|---|---|
| Votre application collecte-t-elle ou partage-t-elle des types de données requis ? | **Oui** |
| Toutes les données sont-elles chiffrées en transit ? | **Oui** |
| Proposez-vous aux utilisateurs un moyen de demander la suppression de leurs données ? | **Oui** (dans l'app, Profil ; et le lien de la politique) |
| Les types de données | les neuf premiers du §3 et `ID appareil` (la liaison de la montre, #207, et le relais des notifications, #280, tous deux allumés), aucun autre |
| Pour chacun : collectée / partagée | **collectée** ; **non partagée** (§1), sauf `ID appareil` : **partagé** avec Google, pour l'acheminement |
| Traitée de façon éphémère ? | **Non** |
| Obligatoire ou facultative | la colonne du §3 |
| Finalités | la colonne du §3 |
| Méthode de création de compte | **Nom d'utilisateur et mot de passe** : le compte se crée sur le site de la résidence, que le bouton « Demander l'accès » de l'écran de connexion ouvre (`/auth/inscription`) ; l'app ne crée aucun compte |
| URL de suppression du compte et des données | `https://coprofirst.fr/supprimer-compte.html` (coprofirst-site#109) ; elle remplace `confidentialite.html#t-droits`, saisie le 17/11/2026 faute de mieux |
| Suppression d'une partie des données sans supprimer le compte | **Oui** : ses annonces, ses réponses, ses commentaires, ses notations de prestataires, et sa mesure d'audience (Profil › Vos droits (RGPD) : « Mesure d’audience », réponse « Non, anonyme » — « Non, je refuse » sur une installation plus ancienne —, et « Effacer mes données de navigation ») |

Puis Contenu de l'app › **Règles de confidentialité** :
`https://coprofirst.fr/confidentialite.html`.

## 6. Ce qui n'est pas mesuré

Le contrôle ne le voit pas (INCONNU, jamais conforme) :

- ce que chaque résidence garde et journalise : son code et sa politique ;
- le manifeste **fusionné** hors d'un build de la release : `verifier_manifeste_fusionne.py`
  le juge après `construire-release.sh` ; sans ce build, INCONNU ;
- un champ neuf dans un envoi **déjà classé** : la table classe l'envoi, pas ses champs ;
- ce qui est saisi dans la Play Console.
