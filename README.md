<!--
SPDX-FileCopyrightText: 2026 Philippe TRESSARD
SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
-->

# CoproFirst pour Android

Application Android native de [CoproFirst](https://github.com/philippe-tressard/coprofirst),
le logiciel libre de gestion de copropriété — Kotlin et Jetpack Compose.

Licence : AGPL-3.0-or-later, avec des permissions additionnelles pour les magasins Android
et deux bibliothèques de Google nommées (« Licence », en fin de page). GitHub l'affiche
« Other » : il ne reconnaît pas l'AGPL quand `LICENSE` porte aussi les permissions.

## Ce que fait l'app

L'app suit les écrans et les choix de l'[app iOS](https://github.com/philippe-tressard/coprofirst-ios), aux couleurs de la charte de CoproFirst — celles de la résidence dès qu'elle est reconnue, au clair comme au sombre.
En français et en anglais : l'interface suit le choix du compte, sinon la langue de l'appareil
(anglais si l'appareil parle anglais, français sinon), et chaque requête la dit au serveur ;
le vocabulaire de copropriété est celui du glossaire du serveur, et ce que la copropriété
rédige reste dans sa langue.

- **Accueil** : « Entrer dans ma résidence », « Découvrir la démo » ou « En savoir plus
  sur CoproFirst ».
- **En savoir plus** : la page de coprofirst.fr raccourcie — ce que fait CoproFirst, un
  aperçu du fil d'une résidence (trois cartes inventées, rendues par l'app), six fonctions —, avec « Entrer dans ma résidence » et « Essayer la démo » collés en bas. Les
  textes sont ceux du site : `contenu.json`, relu sur coprofirst.fr une fois par lancement
  (sans cookie ni donnée de l'utilisateur) et gardé pour le suivant, la copie embarquée à
  défaut (recopiée à l'octet par `scripts/importer-vitrine.sh`) — jamais réécrits dans l'app.
  Dans la langue de l'interface : en anglais, `en/contenu.json` du site et un aperçu du fil
  en anglais (#475).
- **La démo** : trois rôles (conseil syndical, copropriétaire, locataire) ; un toucher
  ouvre la connexion à la démo, l'identifiant public du rôle pré-rempli, et dit où lire
  son mot de passe (« Voir les identifiants publics », sur coprofirst.fr, dans la langue de l'interface).
- **Connectez-vous à votre espace** : l'adresse de la résidence (celle de la fiche
  d'arrivée) se reconnaît pendant la saisie ; une coche paraît dans le champ et le nom
  de la résidence dessous. Sinon, une phrase dit pourquoi (adresse injoignable, pas une
  résidence CoproFirst, résidence à mettre à jour). La dernière résidence ouverte est
  pré-remplie ; elle reste sur l'appareil seul. La démonstration ouvre cet écran à son
  adresse. L'icône du QR code, dans le champ, lit celui de la fiche d'arrivée avec la
  caméra (demandée à ce moment-là, l'image lue sur l'appareil, ni gardée ni envoyée) ;
  une adresse scannée se confirme toujours avant le premier mot de passe.
- **Liens d'application** : un lien vers la démo ou 5Hostachy (un dossier, les actualités, l'accueil,
  la connexion, le QR code d'une étiquette de « Matériel & clés », #816) ouvre l'app — la résidence ouverte si c'est la
  sienne, sinon sa connexion, à son adresse ; une adresse jamais vue se confirme avant
  le premier mot de passe. L'écran visé (un dossier, les dossiers, une page) s'ouvre
  ensuite dans sa résidence — le fil si le compte ne voit pas la page, et l'app le dit ; les liens à jeton
  (vérifier une adresse, choisir un mot de passe) restent au navigateur. Android
  n'associe le lien à l'app que si l'installation sert `assetlinks.json`
  (coprofirst#2788).
- **Se connecter** : adresse électronique et mot de passe, sous la résidence. Avant le
  premier mot de passe envoyé à une adresse jamais vue, « Vérifiez l'adresse » montre
  l'hôte en entier et dit s'il est reconnu comme une installation CoproFirst ; sinon,
  il faut cocher « Je connais cette adresse… » pour continuer. « Mot de passe oublié ? »
  et « Demander l'accès » ouvrent le site de la résidence. Le courriel de la dernière
  connexion réussie est retenu, chiffré par le Keystore, et pré-rempli ensuite. Un refus
  qui suit un mot de passe reconnu (compte en attente, adresse à vérifier, passkey exigée
  de l'administrateur) dit la phrase du serveur, sans accuser les champs (#638).
- **Se connecter avec une passkey** (#638, Android 14 et plus) : sur toute résidence
  (jamais la démonstration), « Se connecter avec une passkey » la fait
  présenter par l'appareil (Credential Manager du système), sans adresse ni mot de passe, comme
  le site. Renoncer ne dit rien ; un appareil sans passkey de la résidence le dit. En dessous
  d'Android 14, la passkey demanderait une bibliothèque de Google que la licence exclut : elle
  passe par le navigateur, au point suivant. Elle ne marche sur une installation
  qu'une fois que celle-ci déclare l'app (`get_login_creds` d'`assetlinks.json`), ce que l'écran dit
  sinon (#698), et accepte son origine (coprofirst#3904). Une passkey s'ajoute et se retire sur le site : « Profil ›
  Sécurité › Passkeys » y mène, au navigateur (#707).
- **La passkey par le navigateur** (#698, avant Android 14 ; coprofirst v4.45.0) : le même bouton
  ouvre la page de la résidence dans un onglet du navigateur, après la confirmation d'une adresse
  jamais vue. La page présente la passkey et rend à l'app un code à usage unique, qu'elle échange,
  une seule fois, contre la session. Le retour passe par Auth Tab, sinon par un lien que le
  système confie à l'app seule ; sans l'un ni l'autre, ou sur une résidence
  ouverte par un autre nom que le sien, l'écran dit quoi faire. Le secret de la demande vit
  cinq minutes dans l'état d'instance, jamais dans un fichier de l'app.
- **Mot de passe temporaire** (#371) : le compte initial d'une installation neuve, que le
  serveur marque (`mot_de_passe_a_changer`), n'ouvre que « Choisir votre mot de passe » —
  le temporaire, puis le nouveau saisi deux fois — et « Se déconnecter », confirmé. Le mot
  de passe choisi, le compte se relit et la résidence s'ouvre en fondu ; si la relecture
  échoue, une phrase le dit et tirer vers le bas la relance. Un écran ouvert avant la
  lecture du compte montre la phrase du refus du serveur, comme l'iOS. À la connexion, le
  compte se lit avant que la résidence s'ouvre (#391) : la porte vient seule, la barre est
  celle du compte dès l'arrivée, et « Garder la session ? » attend que la porte soit levée.
  Le mot de passe choisi, sur la porte comme au Profil, le succès se sent (retour haptique).
- **Passkey à enregistrer** (#638, coprofirst v4.17.0) : l'administrateur inscrit après la
  v4.17.0, sans passkey encore (`passkey_a_enregistrer`), n'ouvre que « Enregistrer votre
  passkey » et « Se déconnecter ». « Ouvrir le site » mène à la page où il l'enregistre ; de
  retour dans l'app, le compte se relit et la résidence s'ouvre.
- **Ce qui ouvre votre compte** (#758, coprofirst v4.62.0) : à la connexion qui suit une réinitialisation du mot de
  passe, les passkeys et les comptes Google ou Apple liés se gardent ou se retirent, un par un ; « Plus tard » laisse entrer.
- **Session gardée** (Android 11 et plus) : après la première connexion, « Ouvrir avec
  votre empreinte ? » propose de garder la session sur l'appareil ; la feuille dit ce qui
  la protège vraiment (biométrie, verrouillage de l'appareil, ou rien). Au lancement
  suivant, l'écran de retour rouvre la dernière résidence par la biométrie, le mot de
  passe à côté ; elle s'ouvre avec la suspension et le contrat que son serveur sert ce
  jour-là (GET /config relu, #451). Une session expirée se renouvelle d'elle-même (POST /auth/refresh, un
  seul à la fois par hôte) ; si le serveur refuse aussi le renouvellement, l'app quitte la
  résidence une fois et ouvre la connexion pré-remplie, « Votre session a expiré.
  Connectez-vous de nouveau. », la session gardée effacée. Se déconnecter ferme la session sur le serveur et efface la session
  gardée ; « Oublier toutes les résidences » ferme celle de chacune et efface tout — une
  résidence qui ne répond pas est dite sur l'écran de connexion.
- **Hors ligne** : pour une résidence dont la session est gardée, la dernière lecture du
  fil, des dossiers, du profil, de l'annuaire et des documents ou photos qu'on y a ouverts est
  gardée sur l'appareil, chiffrée, sept jours au plus (aucune photo des pages réservées :
  Espace CS, Prestataires, Délégations, Paramétrage). Sans réseau, la biométrie passée,
  elle s'ouvre en consultation : « Hors ligne — à jour au… » sous la barre de chaque page
  (Fil, Dossiers, Annuaire, Profil, Ma résidence, fiche d'un dossier), et les gestes qui
  ont besoin du serveur restent en place, grisés — le lecteur d'écran dit pourquoi ; rien
  d'autre ne part (« Vous êtes hors ligne… »). Le réseau revenu, la session se rouvre seule
  et tout se relit. L'appareil qui perd le réseau, l'app ouverte : « ce qui est affiché
  peut dater ».
- **Installation suspendue** : quand la résidence est suspendue (consultation seule), un
  bandeau le dit dès la connexion et sous la barre de chaque page — « Installation
  suspendue — lecture seule. », puis le texte que publie le site ; un geste refusé dit
  pourquoi avec la phrase du serveur, comme un sixième compte refusé en mode limité.
- **App à mettre à jour** (#791) : sous la version minimale que sert la résidence, un bandeau y invite et ouvre la fiche
  du magasin ; « Plus tard » le tait 14 jours. Jamais un blocage ; sans version minimale servie, rien.
- **La résidence ouverte** : la barre du bas, dans l'ordre et avec les libellés réglés
  par l'administration de la résidence, filtrée selon le compte (Espace CS, Prestataires,
  Délégations, Paramétrage ne paraissent qu'à ceux qui y ont droit) ; « Plus » pour les
  autres pages, Profil et À propos. Chaque page du site a son écran dans l'app ; les
  onglets du Paramétrage qu'elle ne porte pas renvoient au site.
  En haut à droite, le nom de la résidence (« où suis-je ») ouvre « Résidences » : celle où
  l'on est, ses rôles et « Se déconnecter » ; les autres résidences de l'appareil, chacune
  avec ses rôles, qu'un toucher ouvre sans se déconnecter d'ici ; « Une autre résidence ».
- **Fil d'activité** (la première page) : en tête, son logement, qui ouvre « Mes lots &
  accès » ; puis ce qui se passe dans la résidence, jour par
  jour (« Aujourd'hui », « Hier », puis la date), le plus récent en tête. Une recherche s'y fait comme
  sur le site : un dossier ou une actualité par la recherche de la résidence (suites, messages et pièces
  jointes compris), et sa carte dit où le mot est trouvé et montre le passage ; toute autre carte par ce qu'elle
  montre ; une recherche refusée se dit et laisse le fil entier. Chaque carte
  dit sa rubrique dans sa teinte, l'heure, la nature d'un dossier, le délai et les dates
  d'un dossier daté, puis le nombre de ses suites (« 3 suites », rien sans suite — compté
  par la résidence pour ce compte), le titre et le début du texte, qui la lit et son lieu, ses pièces
  jointes ; une urgence se dit « Urgent », en rouge. Ce qui est urgent, la résidence le
  sert : un dossier neuf de priorité haute, jusqu'à sa première suite, ou une actualité
  urgente qui n'est pas close. Le liseré rouge, lui, dit que le dossier ou l'actualité presse,
  comme sa pastille « ⚡ Urgent » sur le site et comme la liste des dossiers — même rangé ailleurs.
  Un dossier de catégorie Bug s'efface (carte atténuée comme une archive, gouttière « Bug » en teinte
  secondaire) quand le serveur le dit (`discret`, #647) ; la liste des dossiers ne s'efface pas.
  Un toucher ouvre le résumé (avec « Voir
  sur le site » quand le site a une page), le document (dans l'app, comme ceux de Ma
  résidence), la fiche d'un dossier (celle de Mes dossiers), ou la fiche d'un sondage : voter
  (une réponse, sa précision si elle en demande une, un commentaire, sous la charte de
  respect), les résultats quand le serveur les montre (avant le vote, au-dessus des choix,
  « provisoires » tant que le sondage est ouvert), puis les commentaires — en publier,
  supprimer les siens (confirmé), signaler ceux des autres au conseil syndical (motif
  obligatoire). Tirer la liste la relit ; un fil vide le dit.
- **Profil** (Plus › Profil) : la résidence, le statut et les rôles du compte ; les
  personnes masquées et « Ne plus masquer » ; les
  informations personnelles (sa photo, choisie dans le sélecteur du système, vue avant l'envoi et remplacée d'un
  toucher, ou retirée, #798 ; le nom tel qu'il sera affiché se lit sous la saisie ; une
  nouvelle adresse demande le mot de passe et ne vaut qu'une fois confirmée) ; le mot de passe ; une demande de changement de profil ou de
  bâtiment au conseil syndical ; votre arrivée ou votre achat (coprofirst#4130, #737) — des questions
  facultatives selon le profil, relues, corrigées ou effacées ; vos droits RGPD (le texte du site, politique de confidentialité, réponse à la
  question de la mesure d'audience, export et effacement des statistiques de navigation) ; **la suppression du
  compte** — ce qui sera effacé est dit d'abord, le mot de passe la confirme ; le compte est effacé
  aussitôt, sans retour arrière, et l'app revient à la connexion (#772) ; une demande déposée avant, encore
  ouverte, se dit et se retire. La langue de l'interface, 🌐 Automatique, 🇫🇷 Français ou 🇬🇧 English (le choix vaut
  pour le compte, sur tous ses appareils ; Automatique, l'état de qui n'a rien choisi, suit la
  langue de l'appareil). Le thème de l'appareil (Automatique, Clair, Sombre) ; « Se déconnecter » et « Oublier
  toutes les résidences », au bas du Profil. Mes appareils › Mes TV, à tout profil (à
  partir du contrat 2.18.0, coprofirst v3.131.0) : appairer une Apple TV avec le code de
  huit lettres qu'elle affiche et un nom, la liste des TV du compte (dernière lecture, date
  d'appairage), le retrait confirmé ; se déconnecter du téléphone ne retire pas la TV. La saisie d'un dossier, Essentielle ou
  Complète, sur le compte ; « Ce que j'affiche » : n'afficher que les contenus de mon ou
  mes bâtiments, et les notifications par e-mail et dans l'application, de mon ou mes
  bâtiments et des autres — une case jamais réglée prend le défaut du serveur et le dit.
- **Notifications** : les alertes du compte, « Aujourd'hui », « Hier »
  puis « Plus anciennes » (le jour de Paris, comme le fil), chacune avec l'icône de son type (dossier, document, sondage…),
  dont le nom se lit au lecteur d'écran, son titre, ses pastilles (celles du dossier dont elle parle) et trois lignes de texte au plus.
  Un toucher marque lu et ouvre ce dont elle parle (un dossier, un sondage, un onglet) ; sans écran
  à ouvrir, il déplie le texte, que l'appui long montre toujours en entier. « Tout marquer lu » en haut, le
  nombre de non lues sous le titre ; « Supprimer les lues » en tête de la liste ;
  « Modifier » pour en choisir plusieurs et les supprimer — toute suppression se confirme,
  elle est définitive ; les lues supprimées, un avis le dit. Balayer vers la droite marque
  lu, vers la gauche supprime. Tirer la liste la relit. La cloche, en haut de chaque page
  de la résidence, ouvre la liste en feuille ; un point y dit qu'une alerte attend (le
  nombre, au lecteur d'écran). Les notifications sur le téléphone (#280) : l'offre « Être averti sur ce
  téléphone » en tête de la cloche, puis l'alerte d'une actualité ⚡ urgente sonne
  et, chez le conseil syndical et l'administrateur, celle d'un dossier urgent (coprofirst#4325, #790).
  L'app la lit ensuite auprès de la résidence (#701) et l'affiche, sans resonner : son titre, ses pastilles et le
  début de son texte ; la toucher ouvre ce dont elle parle. Google n'en voit rien, et un écran verrouillé qui masque les contenus
  n'en montre rien. Si la lecture n'aboutit pas, la phrase fixe reste, qui ouvre la cloche. Allumées depuis le 20/12/2026
  (`RelaisPush`), dans une app construite avec la configuration Firebase (pas la CI), et seulement auprès d'une
  résidence qui dit servir le plancher (`contrat/plancher.env`).
- **FAQ** : les questions de la résidence par catégorie, une réponse dépliée à la fois, et leur recherche (#833) ;
  « Partager le lien » d'une question ; « Créer un dossier » et le Manuel utilisateur, dans la langue de l'interface
  quand la résidence le sert en anglais (v3.147.0), en français sinon. La rédaction reste au site,
  et l'écran ne le dit qu'à qui le serveur l'ouvre.
- **Mes lots & accès** (onglet « Accès ») : ses lots et leurs caractéristiques (vue du
  locataire, du bailleur, ou de tous les autres), nommés par leur porte ou leur place, puis leur
  numéro (« Place 50 (lot 490) », coprofirst#3975, #675), dont le nom courant du lot et sa désignation au
  règlement (coprofirst#3959, #672) ; ses badges Vigik et télécommandes,
  « Signaler perdu », « Nouvel accès » (pour un de ses lots : le motif, un commentaire, et ce que le syndic facturera, lu avant
  d'envoyer) et « Déclarer un accès » ; « Mes demandes », où chacune en est, et « Ma liste est à jour » quand le conseil le demande (coprofirst#4370, #812) ; la
  personne extérieure qui a un badge en main (infirmière, proche, artisan : sa fonction, son nom,
  son téléphone et son courriel touchables), et, au copropriétaire du lot, « Confier », « Modifier
  la personne » et « Reprendre » (#632) ; confié avant une vente, « Confier » à un autre si la fiche ne lui est pas ouverte (#748) ; sous chaque badge, son lot, la date de
  sa dernière modification, « Chez le locataire » s'il lui est remis (jamais au locataire
  lui-même) et la note du conseil syndical pour l'occupant — le commentaire du conseil reste au
  conseil (coprofirst#3849, coprofirst#3850) ;
  ce que le bailleur a confié au locataire, et, au bailleur, la vue par locataire avec
  « Tout récupérer » ; la gestion locative (baux actifs, archives, inventaire ; les badges de chaque bail, #667, que
  le bailleur remet à son locataire et reprend, un par un, au choix ou d'un « Auto », #681 ; et son historique, bail supprimé compris, #676), au bailleur pour SES lots — un membre du conseil qui loue le sien compris ; ceux de la résidence sont en Espace CS › Baux (#656), sans lien d'ici (coprofirst#4032, #697). La liste se plie par
  personne puis par lot, un seul ouvert à chaque étage (coprofirst#4364, #810).
  Le locataire lit de même tous ses baux, une carte par propriétaire, terminés et supprimés compris (#676).
  Il rend à son propriétaire un lot, avec un motif et un
  commentaire, ou lit pourquoi il ne le peut pas ; le bailleur voit et retire un locataire rattaché sans bail ; les deux et le
  conseil commentent tout bail — un mot daté, qui ne se modifie pas — et relisent les lots rendus ou retirés sans bail (coprofirst#4055, #716).
  Des baux que l'app n'a pas pu lire se disent : aucun lot n'est alors dit vacant ni occupé (#712).
  « Ma fiche » (coprofirst#4026, #696) : tout ce que la résidence sait de soi sur une
  page — coordonnées, lots, baux, badges, dossiers, participation, compte —, d'un autre son seul nom, et son PDF, qui s'ouvre dans
  l'app et se partage.
  « Où se trouve mon lot », sous chaque lot et dans « Ma fiche »
  (coprofirst#3931, #660) : son étage à l'échelle, le sien en or, à agrandir et à déplacer du doigt ; ceux des autres restent muets.
  Le tableau des charges, créer ou terminer un bail et tenir l'inventaire restent sur le
  site, et l'écran le dit.
- **Prestataires** (conseil syndical) : fiches, contrats et consommations ; la moyenne des
  avis sur chaque carte (« Excellent · 4,33/5 ») ; les documents d'un contrat s'ouvrent dans
  l'app, comme ceux de Ma résidence ; les avis du conseil, par exercice et par
  intervention, chacun dans la teinte de son état. « ⭐ Noter » un prestataire, depuis sa fiche
  ou la carte d'un contrat, en choisissant le dossier jugé (la recherche de la page Dossiers ;
  l'ajouter comme intervenant se confirme), en cochant ses points forts et faibles — ils
  composent la phrase du commentaire, montrée avant l'envoi, que suit le texte libre — enregistrée
  en français, elle se lit dans la langue du lecteur (« Strengths: on time. »), le texte libre tel
  qu'écrit ; « Modifier cet avis » pour son auteur, « Retirer
  cet avis » pour le conseil, chacun selon le droit servi. Créer, corriger ou archiver une
  fiche, un contrat ou un relevé restent sur le site.
- **Délégations aidant** (Plus › Délégations) : les délégations que le compte voit, leur
  état et leur période ; « Accepter » et « Révoquer » (confirmé) quand le serveur les ouvre
  au compte ; au conseil syndical, « Nouvelle délégation » (personne aidée, proche aidant,
  motif, date de fin facultative). Une délégation est en lecture seule : l'aidant consulte,
  sans agir au nom de la personne aidée.
- **Mes dossiers** : Liste, Kanban (au conseil et aux copropriétaires) et Archives. Sur la
  ligne de sa date, une carte dit le nombre de suites du dossier, tel que la résidence le compte
  pour ce compte (rien sans suite), et qui a la main — le conseil, le syndic, un prestataire, ou l'état
  final —, avec le nom du prestataire au bas de la carte ; le Fil dit de même. La liste cherche au serveur (et propose les archives trouvées), se filtre par suivi, par
  nature et par « ce qui me concerne » ; un appui long copie le numéro, partage le lien
  ou archive, si le serveur le permet. Au Kanban, « Déplacer
  vers… » change l'état — clore prévient quand des dossiers liés pourraient être
  fusionnés, ce qui se fait sur le site. Les Archives se rangent par année. La fiche montre le fil du dossier (la
  demande, la suite, les comptes rendus, la synthèse) et ses messages ; en bas, ses gestes
  selon ce que le serveur ouvre au compte : « Partager » (copier le lien, le partager et,
  pour un dossier daté à venir que le serveur propose, « Ajouter à mon agenda » — l'agenda
  de l'appareil s'ouvre sur l'évènement prérempli : titre, dates, lieu, description et lien ;
  jamais la description d'un dossier réservé au conseil, que le serveur ne sert pas — et
  « Autre agenda… » : Google Agenda, Outlook.com, Outlook — Microsoft 365, Yahoo Agenda, par
  leur page préremplie), Répondre, Ajouter
  une suite (un commentaire ou un nouvel état ; le conseil y met le dossier en stand-by, avec un jour de reprise
  et un mot, et les cartes disent « Stand-by jusqu'au … » ; clore un dossier « À confirmer » demande sa date de fin), Modifier (seuls les champs changés partent), épingler ou marquer urgent, archiver.
  Chaque entrée de la suite se corrige ou se supprime (« ⋯ »), si le serveur le permet ;
  son propre message aussi, tant que le dossier n'est pas clos (un texte mis en forme sur
  le site se modifie depuis le site). 🚩 signale le dossier au conseil syndical à qui la lit sans pouvoir la corriger ; le
  « ⋯ » d'une suite écrite par un autre la signale, ou masque ce que publie son auteur.
  À l'auteur d'un dossier Bug que l'éditeur juge du ressort de la copropriété, un encart
  propose de le reclasser dans la catégorie servie (et dit qui le lira) : « Reclasser » le
  fait lire comme les autres dossiers de cette catégorie, « Garder privé » le clôt — l'un et
  l'autre confirmés, puis la fiche se relit (coprofirst#3733).
  « Nouveau dossier » (le « + » du haut) : catégorie, titre, description, lieu, urgence —
  les photos et ce que le conseil désigne se règlent sur le site. « Modifier » règle aussi
  ses prestataires (ajouter, retirer, réordonner), selon le droit servi.
  En saisie Essentielle (Profil), ce qui n'est pas essentiel pour la catégorie se range
  dans « Plus de détails », replié — à la création comme à la modification.
- **Ma résidence** : la Fiche (photo, immatriculation, lots, assurance et syndic — qui
  ouvre l'annuaire du syndic —, composition par bâtiment ; règles, plans, règlement,
  comptes-rendus d'AG et diagnostics en bandeaux pliés, chacun s'ouvrant dans l'app — un PDF page à page, une
  image entière, « Partager » et « Ouvrir dans une autre app » ; à côté de la page en fenêtre
  large ; un autre type de fichier, dans l'app de l'appareil, #274) ; aux
  propriétaires et au conseil, le Carnet d'entretien (un bandeau par équipement, visites en retard
  en tête, « À venir » sur un contrat qui n'a pas commencé, filtre par périmètre) et le Règlement (poser une question à l'assistant, lire
  son avis, ses fondements et les extraits qu'il cite ; « Signaler la réponse de
  l'assistant » au conseil syndical). Le bilan de l'exercice se lit
  encore sur le site.
- **Annuaire** : le conseil syndical (par bâtiment, président et gestionnaire mis en
  avant, groupe WhatsApp) et le syndic (espace client, contacts) — un toucher appelle ou
  écrit.
- **Communauté** : les rubriques que le site ouvre au compte (un gestionnaire n'a que
  l'Avis ; un compte suspendu lit le motif du serveur). **Sondages** en cours puis
  archivés, chacun ouvrant sa fiche (vote, résultats, commentaires) ; « Créer,
  modifier ou stopper un sondage se fait sur le site » ne se dit qu'à qui le serveur le
  permet. **Boîte à idées** : les plus soutenues d'abord, un filtre par état, le cœur pour
  voter, « + » pour proposer une idée. **Petites annonces** : type, catégorie, tri ;
  l'annonce ouverte (photos, contact, état pour son auteur, suppression à qui le serveur
  l'ouvre), « + » pour en déposer une — les photos s'ajoutent sur le site. **Avis** sur
  l'application : filtre par note, réponse de l'équipe ; donner son avis, le corriger,
  l'archiver ou le restaurer. Une idée ou une annonce ouverte porte le fil des réponses
  (répondre, supprimer la sienne, signaler celles des autres) et « Signaler » au conseil
  syndical ; chaque contenu dit qui le lit et où. « Masquer ce que publie… » l'auteur d'une annonce, d'une réponse ou d'un commentaire de
  sondage (un résident nommé,
  hors du conseil) ; ce qu'il publie ne se voit plus, et se rétablit au Profil.
- **Espace CS** (conseil syndical) : les onglets que le serveur ouvre au compte, rangés dans les
  rubriques du site (À traiter, Lots & occupants, Accès & matériel, Conseil), comme ceux du Paramétrage (#809).
  **Comptes & accès** — la file de travail du conseil : les comptes à valider, puis les
  demandes de badges et de télécommandes, chacune approuvée (un nouvel arrivant, les codes
  remis) ou rejetée ; ce que la personne a dit de son arrivée ou de son achat s'y lit et s'y complète, « J'emménage »
  coche l'accueil, dont le message de bienvenue part aussi au groupe WhatsApp, sauf si le conseil le décoche (coprofirst#4342, #795), et les lots que le fichier du syndic met à sa société se rattachent d'une case (#737) ; « Départs », sous la file, ouvre la page du site (#740) ; entre les deux, deux locataires sur un même lot (coprofirst#4323, #788) — l'hypothèse du serveur, que le conseil confirme (« Même foyer »), ou le départ de celui qui est parti, ses lots rendus nommés avant de confirmer. Une demande de badge s'y ouvre par « Traiter » (#812).
  **Badges & télécommandes** — les demandes à traiter, étape par étape, celles que le serveur dit et dans son ordre, jusqu'au courriel au
  syndic, qui ne part qu'après lecture ; le stock par type et par bâtiment, l'entrée des badges reçus et son envoi au syndic (coprofirst#4370, #812) ; puis qui détient quoi : un badge ou une télécommande remis en main propre s'y enregistre, chaque type s'exporte en classeur (#855), chaque accès se corrige
  de sa carte — code, état, accès, lot et porteur, ou remis en stock —, et un administrateur y supprime une ligne saisie par erreur (#821) : en
  tête, les écarts des badges à leurs lots et ceux des télécommandes à leurs accès fixes,
  repliés sur leur nombre de constats, dépliés d'un toucher, chacun avec les lots qu'il cite et
  les badges ou télécommandes sans lot ; puis la recherche par code, porteur ou lot, le type et le stock ; une ligne par porteur, avec ce qu'il
  détient, dépliée d'un toucher sur ses badges puis ses télécommandes, une à la fois (coprofirst#4423, #832). Un accès dit s'il est détenu par
  un prestataire ou confié par son lot à une personne extérieure (#632), chez quel locataire il est (coprofirst#3958, #668), s'il est une exception décidée par le conseil, quand et par qui il a été modifié, et le commentaire du
  conseil, que le porteur ne voit pas ; enregistrer, corriger ou retirer un accès reste
  au site. **Reporting** — le suivi des dossiers en lecture (chiffres, répartitions
  croisées, le plus ancien en tête), celui des entretiens périodiques, puis les
  renouvellements ; toucher un dossier l'ouvre. **Annonces Hall** — créer une affiche, puis
  celles en cours et archivées avec leurs gestes ; les photos, l'assistant, l'aperçu,
  WhatsApp et le PDF restent au site. **Annuaire CS & Syndic** — les fiches du conseil puis
  du syndic, à corriger, ajouter, retirer (et, pour le syndic, ordonner) ; une fiche se relie dès la
  saisie au seul inscrit de ce prénom et de ce nom, « Délier » l'en détache (#811) ; elle nomme l'inscrit
  lié, et une fiche devenue celle d'un autre se confirme avant de garder ce lien (#825). **Courriels
  dossiers** — ce que la relève a fait de chaque message reçu à l'adresse des dossiers, et
  pourquoi, avec leur recherche et leur filtre par issue (#833) ; « Dossier #… » ouvre le dossier rejoint. **Baux** — tous les baux de la résidence,
  actifs et archives, une section pliable par personne (coprofirst#3936, coprofirst#4364, #664, #810), avec leur inventaire (coprofirst#3918, #656), qu'on cherche par
  locataire, bailleur, lot, e-mail ou téléphone ; « Nouveau locataire » (#636) — le locataire qui emménage sur un ou plusieurs
  lots, dont le bail en cours se termine — puis corriger ou terminer un bail sans bailleur, et
  annuler une sortie enregistrée d'avance (#734) ;
  les badges du lot de chaque bail (coprofirst#3934, #664), que le conseil
  remet ou reprend tant qu'aucun copropriétaire n'y est inscrit, avec l'historique des remises ; aux Archives, les locataires successifs de chaque lot (#788) ; l'historique de chaque bail, supprimé compris (#676) — sous chaque bail aussi, d'un
  toucher, et avec une date d'entrée facultative (coprofirst#3955, coprofirst#3956, #667) ; et, une
  fois par personne, le message de bienvenue d'un locataire, au fil et, sauf si on le décoche, au groupe WhatsApp (coprofirst#3935, #670, #795), tant que le serveur ne juge pas son arrivée ancienne (coprofirst#3973, #679). **Fiches** — la
  recherche d'une personne ou d'un lot (coprofirst#3780, #661), à filtres
  cumulés, puis sa fiche complète en lecture : lots, baux, mandats, badges, dossiers, participation, ce qui reste à
  vérifier, et d'une fiche à l'autre par ses liens — copropriétaires d'un lot, porteurs d'un badge, auteur d'un dossier (coprofirst#3954,
  #666) ; son arrivée ou son achat déclaré, d'où le conseil prépare le bail, repris de ses réponses, ou ouvre la vente sur le
  site, et note ce qui est traité (#737) ; une personne sans compte a la sienne (coprofirst#3972, #674) ; l'export en PDF reste au site.
  **Plan des lots** (coprofirst#3931, #660) — où est chaque lot : le plan de chaque
  étage dessiné, bâtiment par bâtiment, la résidence vue d'en haut, et la coupe, qui range tous les lots ; toucher un lot mène à sa
  fiche, qui montre son étage à son tour. Le dessin et le dépôt des photos restent au site. **Matériel & clés** (coprofirst#4362, #814) — où est chaque clé et chaque matériel de la copropriété, et qui l'a : prendre et rendre d'un appui, confier à un compte, un prestataire ou une personne sans compte, changer la date de retour, la tournée (vu, introuvable, retrouvé), les fiches et leurs photos, l'historique, les étiquettes en PDF, les Archives ; le stock des consommables, dont on prend et qu'on réapprovisionne (coprofirst#4415, #831) ; un bandeau pliable par type ; le périmètre du rangement, à côté du lieu exact (coprofirst#4435, #838) ; l'alerte d'un retour attendu ouvre la fiche. Les écrans de hall sont coupés
  (v3.134.0) : une TV s'appaire depuis Profil › Mes TV.
- **Paramétrage** (administration et opérateur de la plateforme), en partie :
  **À traiter** (la file des comptes et des demandes de badge, celle de l'Espace CS, puis
  les demandes de changement de profil : approuver, ou rejeter avec un motif facultatif),
  **Utilisateurs** (recherche, type, état du compte, compteurs ; la fiche d'un compte,
  ses rattachements, et les gestes que le serveur offre : interdire ou réautoriser la
  communauté, ajouter ou retirer un rôle (Administrateur et Opérateur : sous mot de passe, #758), confirmer un nouveau nom, rejouer l'auto-match des lots, supprimer —
  chacun confirmé s'il le faut, puis annoncé), **Télémétrie** (quatre vues — jour, 30 jours, 12 mois, 10 ans —, le filtre « sans le
  gestionnaire du site » quand il change quelque chose, les nombres clés, le graphe,
  « Accès : site ou application » — les vues par canal —, les pages les plus vues avec leur
  accès, et les utilisateurs actifs) et **Maintenance** (à l'opérateur, la
  santé des tâches planifiées et leurs échecs récents ; à l'administration, le dernier
  export de la copropriété). Les autres onglets sont « Sur le site », chacun avec son
  lien, et, sous « Audit lots », le chemin vers Espace CS › Baux — celui de l'administrateur hors du conseil, par la page du site (#697) ; lancer une tâche ou un export reste au site, et l'écran le dit.

- **Mesure d'audience** : comme sur le site, la résidence compte les écrans vus (sous le
  chemin de la page équivalente du site, canal « android », et la classe de l'appareil :
  téléphone, tablette, TV, montre, voiture ou ordinateur), pour ses statistiques de
  fréquentation. Elle demande d'abord au compte, à l'ouverture, s'il accepte d'y être rattaché (#757) : sans réponse, ou sur un « Non, anonyme » (Profil › Vos droits, #769), les
  pages comptent sans lui ; sur un « Non » donné avant ce texte, ou hors d'une résidence ouverte, rien ne part. Ni modèle ni identifiant d'appareil, rien chez l'éditeur.
- **À propos** (Plus) : la résidence et la mention de son pied de page (©, texte libre,
  version de l'app) ; ses mentions légales et sa politique de confidentialité, lues dans
  l'app (« Logiciel libre » sous les mentions), dans la langue de l'interface si elle est traduite, sinon en français ; le site de CoproFirst, le code du serveur
  et celui de l'app (AGPL §13) ; chaque composant tiers embarqué, par le téléphone ou par la
  montre, et sa licence entière — la liste est confrontée au build de chacune des deux à ce
  qu'elle embarque vraiment, et la montre emporte les mêmes textes dans chaque copie, sans
  écran pour les lire (comme l'Apple Watch).
- **Écran** : portrait au téléphone ; sur tablette, pliable déplié ou fenêtre de bureau,
  toutes les orientations et le multi-fenêtre (comme l'iPad). Dès que la fenêtre est large
  (600 dp, quel que soit l'appareil), une barre latérale liste toutes les pages, puis
  Profil et À propos, à la place de la barre du bas ; passer de l'une à l'autre garde la
  page ouverte. Le fil, « Mes dossiers » (Liste, Archives), « Ma résidence » (l'avis d'une
  question du règlement, l'annuaire du syndic, le dossier d'une entrée du carnet), les petites
  annonces, les Courriels et le Reporting de l'Espace CS, et les documents (Ma résidence,
  le fil, les contrats des prestataires) y tiennent la liste et la fiche côte à côte : la carte ouverte se souligne, « Aucune sélection » tant que rien n'est
  choisi ; la fiche ouverte reste ouverte à la rotation, au pli, au multi-fenêtre (#69).
  Un pliable déplié en livre devient un **carnet** (#242, comme l'iOS) : les intercalaires
  sur la tranche droite remplacent les barres, la liste se tient à gauche du pli et la
  fiche à droite ; le Fil s'y lit une journée par double page (l'éphéméride en tête, « Veille »
  et « Lendemain » au pied de la page, ou balayer la page loin des bords) ; **pincer** la page
  ouvre sa semaine sur toute la double page (du lundi au jeudi à gauche, du vendredi au dimanche
  à droite, chaque carte au jour que l'API lui sert, `GET /flux?du=&au=`), écarter les doigts sur
  un jour ou toucher son en-tête le rouvre (#286) ; « Ma résidence » s'y lit en double page, son
  **sommaire** à gauche (les rubriques de la Fiche dans l'ordre du site, puis le Carnet
  d'entretien et le Règlement ouverts au compte) et la page choisie en face, la première d'office
  (#287) ; il rouvre la résidence où on l'avait refermée (marque-page gardé sur
  l'appareil seul, effacé à la déconnexion ; un téléphone ordinaire n'en garde aucun).
- **Montre Wear OS** (`montre/`, #207) : la même app Google Play, pour
  la cloche de la dernière résidence ouverte, en lecture seule — pendant de l'Apple Watch.
  **La liaison au téléphone est allumée** depuis le 18/12/2026 (`LiaisonMontre.ACTIF`, un seul
  drapeau pour les deux côtés), par le Data Layer des Google Play services. Tant qu'aucune
  résidence ne l'a reliée, la montre dit « Ouvrez CoproFirst sur le téléphone pour relier la
  montre » ; sans montre, ou si Google Play services échoue ou se tait, le téléphone se conduit
  comme sans elle (rien de visible, rien n'attend plus de 5 s). Les deux bouts sont testés par un
  canal simulé ; le passage réel entre un téléphone et une montre appairés reste à constater sur
  une vraie montre (#207). Les écrans : la cloche (le nom
  de la résidence ; les non lues, urgentes devant ; « Déjà lues », repliée ; chaque ligne
  avec l'icône de son type, son titre sur deux lignes et son âge relatif ; « Aucune alerte ») et le détail
  (titre, date, le corps en entier rendu comme sur le téléphone, et « Continuer sur le
  téléphone » quand l'alerte vise une page : la page s'ouvre sur le téléphone).
  Reliée par le téléphone (la dernière résidence ouverte), la montre lit la cloche avec un
  jeton de montre qui ne lit qu'elle, gardé chiffré ; il se retire à la déconnexion. La tuile dit
  « 2 nouvelles alertes · dont 1 urgente », sans titre ni résidence, et ouvre la cloche ;
  la complication du cadran montre le logo, avec un point s'il y a du non lu, sans nombre.
  La cloche vue se compte à la mesure d'audience de la résidence, comme au téléphone (page
  `/notifications`, classe « montre », par le jeton de montre), à son ouverture et à chaque
  retour au premier plan — seulement si le téléphone l'a permis : l'installation sert le
  contrat 2.19.0, qui rattache le lot au compte, et le compte ne l'a pas refusée (#434).
  Sans réseau, l'app, la tuile et la complication lisent la dernière lecture gardée,
  chiffrée, datée (« Hors ligne — à jour au … à … »), comme le téléphone.
  Ce que la montre partage avec le téléphone vit dans
  `partage/` (#206) : le client HTTP, les formats du site, l'alerte reçue, le découpage du
  texte riche — écrits une fois.

Ce qui reste à faire se lit dans les issues ouvertes du dépôt.

## Construire

Prérequis : JDK 21, SDK Android avec la plateforme 37.2, Python 3 (chaque build génère
palettes, tables et constantes par `python3 -I scripts/generer_*.py`), et `reuse` (le
pre-commit et le pipeline jugent la conformité REUSE ; sans lui, INCONNU).

```bash
brew install openjdk@21 python3 pipx
brew install --cask android-commandlinetools
sdkmanager "platform-tools" "platforms;android-37.2"
pipx install "$(grep '^reuse' scripts/requirements.txt)"
```

`reuse` à la version de `scripts/requirements.txt`, celle de la CI : une autre version rend la
conformité INCONNUE au poste (`scripts/reuse-au-poste.sh`) ; Dependabot en propose les montées.

Un clone **complet** : la version se déduit de l'historique (nombre de commits) — un clone
superficiel (`--depth`) arrête le build, la version n'y étant pas connue. Puis armer le hook, une
fois par clone :

```bash
git config core.hooksPath .githooks
```

Le hook refuse aussi un commit en retard sur `origin/main`, par le contrôle partagé de claude-config (#649).

```bash
bash scripts/pipeline.sh   # sous le verrou commun du poste
```

`JAVA_HOME` et `ANDROID_HOME` (ou `local.properties`, `sdk.dir=…`) doivent désigner
le JDK 21 et le SDK.

Les tests d'interface au poste (`bash scripts/tests-interface.sh`, et les captures du magasin,
`scripts/captures-play.sh`) tournent sur l'émulateur `coprofirst`, un Pixel 8 sous Android 37
(image `google_apis`, `arm64-v8a` sur un Mac à puce Apple). Un émulateur qui ne répond pas arrête
le script en quelques minutes, sortie 2. L'appareil est à créer une fois :

```bash
sdkmanager "emulator" "system-images;android-37.0;google_apis;arm64-v8a"
avdmanager create avd -n coprofirst -k "system-images;android-37.0;google_apis;arm64-v8a" -d pixel_8
```

Le rapport d'environnement de début de session (`.claude/env-report.sh`) dit ce qui manque.

La release pour Google Play (les AAB du téléphone et de la montre, signés par la clé de téléversement, au poste seulement,
jamais en CI) : `bash scripts/construire-release.sh`, qui finit par le contrôle avant soumission
et l'étiquette `v<version>` (sans elle, les AAB sont retirés), puis dit la déclaration de la
version à ouvrir dans coprofirst, dont la CI lit ces étiquettes (#332) — la marche à suivre est dans
`docs/play-store/guide-philippe.md` (« Avant CHAQUE envoi »), la clé, son rangement et Play
App Signing dans `docs/signature-android.md`.
Les étiquettes `v<version>` sont les versions soumises, les seules que ces scripts lisent (ce que la
piste sert se constate dans la Play Console : le guide, « Constater la publication », #410) ;
les `archive/*` gardent les copies de travail des sessions archivées (essais compris) —
gardées, jamais construites ni soumises (#340).

## Contrat d'API

`contrat/openapi.json` est la pièce jointe de la release de coprofirst au plancher
(`contrat/plancher.env`) ; sa provenance est dans `contrat/PROVENANCE.md`. Le
réimporter : `bash scripts/importer-contrat.sh` (`gh` authentifié). Chaque jour, le
workflow « Concordance avec CoproFirst » (`scripts/concordance.py`) vérifie l'écart au
plancher — pièces identiques, contrat servi par chaque installation connue
(`INSTALLATIONS`), et logiciel servi dès qu'une porte logicielle vit (#631) — et dit si une release plus récente permettrait de le monter. Chaque
verdict a son ticket (`scripts/signaler_ci.py`) : un écart au plancher ouvre ou complète le
sien, que le retour au vert ferme ; une montée possible est une information, jamais un rouge,
tenue dans **un** ticket `a-monter` (comme l'iOS), qui se ferme à la main quand le plancher
monte, et seul quand la dernière release n'apporte rien à l'app — même contrat, rien de généré,
aucune clé ni aucun terme neufs (#863) ; un INCONNU rougit le workflow. Le résumé compte aussi les branches distantes sans PR
ouverte.

Un rouge de `main` ou d'un passage planifié, dans n'importe quel workflow, ouvre ou complète
un ticket « CI rouge : <workflow> » — le dernier pas de chaque job ; une PR, jamais
(`scripts/signaler_ci.py`, tenu par `scripts/verifier_ci.py`). La même cause (job et test, ou
étape) se tait 12 h après son dernier signalement ; une autre s'écrit tout de suite.

L'analyse CodeQL (`.github/workflows/codeql.yml`, #368) couvre le Kotlin, Actions et Python,
à chaque PR, sur `main` et chaque semaine. Le Kotlin se compile sous l'extracteur, avec la
préparation commune ; c'est une configuration avancée, la configuration par défaut de GitHub
ne sachant pas construire l'app. Les alertes se lisent dans l'onglet « Security » du dépôt.

## Licence

AGPL-3.0-or-later, avec des permissions additionnelles (article 7) : la distribution par
les magasins d'applications Android, et la liaison avec deux bibliothèques de Google Play
services, nommées, et elles seules — Firebase Cloud Messaging (notifications) et Wearable
(lien avec la montre), décision du 16/11/2026, restreinte le 17/11/2026 au retrait du client
push, rouverte à Firebase Cloud Messaging le 18/11/2026 (« voie A », #280).
Voir `LICENSE` et `LICENSES/` ;
`scripts/verifier_dependances_google.py` refuse toute autre bibliothèque de ces familles
déclarée, et le build (`scripts/generer_composants_tiers.py`) toute bibliothèque embarquée
que ces deux-là ne requièrent pas.
Conformité [REUSE](https://reuse.software) : `reuse lint`.
