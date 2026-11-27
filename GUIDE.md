# Guide d'installation de Familly (débutant)

Durée : environ 45 minutes, une seule fois. Tout se fait depuis un navigateur, rien à installer sur l'ordinateur.

Ce que tu vas faire :

1. Rendre le dépôt GitHub privé (recommandé)
2. Créer le projet Firebase (la base de données gratuite de l'appli)
3. Activer la connexion Google
4. Déclarer l'appli Android et télécharger son fichier de configuration
5. Créer la base de données et coller les règles de sécurité
6. Donner les secrets à GitHub
7. Faire construire l'APK par GitHub
8. Installer l'appli sur les téléphones
9. Premier lancement : créer la famille et inviter

Avant de commencer, garde sous la main le fichier **familly-secrets.txt** que je t'ai transmis dans la conversation. Il contient la clé de signature de l'appli et ses mots de passe. **Ne le publie jamais**, range-le dans un endroit sûr (gestionnaire de mots de passe, Google Drive privé). Si tu le perds, il faudra désinstaller et réinstaller l'appli sur les trois téléphones (les données, elles, restent dans Firebase).

---

## 1. Rendre le dépôt privé (recommandé)

Ton dépôt `Doun22/Familly` est **public** : n'importe qui peut lire le code. Le code ne contient aucun secret, mais une appli familiale n'a aucune raison d'être visible.

1. Va sur https://github.com/Doun22/Familly
2. **Settings** (roue dentée en haut) > tout en bas, **Danger Zone** > **Change visibility** > **Make private**.

## 2. Créer le projet Firebase

1. Va sur https://console.firebase.google.com avec ton compte Google.
2. **Créer un projet** > nom : `familly` > Continuer.
3. Google Analytics : **désactive-le** (inutile ici) > **Créer le projet**.

Le forfait gratuit (Spark) suffit largement pour une famille. **Aucune carte bancaire n'est demandée.**

## 3. Activer la connexion Google

1. Menu de gauche : **Créer** (Build) > **Authentication** > **Commencer**.
2. Onglet **Mode de connexion** (Sign-in method) > **Google** > **Activer**.
3. Choisis ton adresse e-mail comme « adresse e-mail d'assistance » > **Enregistrer**.

Fais cette étape **avant** la suivante : le fichier de configuration téléchargé ensuite doit contenir la connexion Google.

## 4. Déclarer l'appli Android

1. Page d'accueil du projet (icône maison en haut à gauche) > bouton **Android** (le petit robot) pour ajouter une appli.
2. **Nom du package Android** : `fr.familly.app` (exactement, en minuscules).
3. **Pseudo** : Familly.
4. **Certificat de signature SHA-1** : copie la ligne `SHA1:` du fichier familly-secrets.txt (seulement la suite de chiffres et lettres séparés par `:`).
5. **Enregistrer l'appli**.
6. Télécharge le fichier **google-services.json** proposé. Garde-le, il sert à l'étape 6.
7. Clique **Suivant** jusqu'à la fin (ignore les instructions pour développeurs).
8. Ajoute aussi l'empreinte SHA-256 : roue dentée **Paramètres du projet** > carte de l'appli Android en bas > **Ajouter une empreinte** > colle la ligne `SHA256:` du fichier secrets.

> Si tu ajoutes une empreinte plus tard, retélécharge google-services.json et remplace le secret de l'étape 6.

## 5. Créer la base de données et ses règles

1. Menu de gauche : **Créer** > **Firestore Database** > **Créer une base de données**.
2. Emplacement : **eur3 (Europe)** ou **europe-west9 (Paris)**. Ce choix est définitif.
3. Mode : **production** > **Créer**.
4. Onglet **Règles** : efface tout le contenu, puis colle le contenu du fichier [`firebase/firestore.rules`](firebase/firestore.rules) de ce dépôt (sur GitHub, ouvre le fichier puis le bouton « Copy raw file »).
5. **Publier**.

Ces règles sont ce qui empêche ta fille de voir ce que tu ne lui as pas ouvert, et ce qui empêche quiconque hors de la famille de lire vos données. Sans elles, l'appli refusera de fonctionner (c'est voulu).

## 6. Donner les secrets à GitHub

Sur https://github.com/Doun22/Familly > **Settings** > **Secrets and variables** > **Actions** > **New repository secret**. Crée ces 5 secrets (nom exact, en majuscules) :

| Nom du secret | Valeur |
|---|---|
| `GOOGLE_SERVICES_JSON` | Ouvre google-services.json avec le Bloc-notes, copie **tout** le contenu |
| `SIGNING_KEYSTORE_BASE64` | Le long bloc de texte en bas de familly-secrets.txt |
| `SIGNING_STORE_PASSWORD` | Le mot de passe indiqué dans familly-secrets.txt |
| `SIGNING_KEY_PASSWORD` | Le même mot de passe |
| `SIGNING_KEY_ALIAS` | `familly` |

## 7. Faire construire l'APK

1. Onglet **Actions** du dépôt. Si GitHub demande d'activer les workflows, accepte.
2. À gauche : **Construire l'APK** > à droite, bouton **Run workflow** > choisis la branche `claude/family-management-android-app-hh45e3` > **Run workflow**.
3. Attends environ 5 minutes que la pastille devienne verte.
4. Le fichier apparaît dans **Releases** (colonne de droite de la page d'accueil du dépôt) : `Familly-1.0.X.apk`.

Si la pastille est rouge : clique dessus, puis sur l'étape en erreur. Le message le plus courant est « Secret … manquant » : reprends l'étape 6. Sinon, copie-moi le message d'erreur.

> Dépôt privé : les Releases ne sont visibles que si tu es connecté à GitHub. Sur le téléphone, connecte-toi à github.com dans le navigateur, ou télécharge l'APK sur l'ordinateur et envoie-le-toi.

## 8. Installer sur les téléphones

Sur chaque téléphone :

1. Ouvre le lien de la Release dans le navigateur, télécharge le fichier `.apk`.
2. Ouvre le fichier téléchargé. Android demande d'autoriser l'installation depuis cette source : **Paramètres** > autoriser > reviens et **Installer**.
3. Play Protect peut afficher « Appli inconnue » : c'est normal pour une appli qui ne vient pas du Play Store. Choisis **Installer quand même**.
4. Au premier lancement, accepte les **notifications**.
5. Dans l'appli : **Plus** > **Réglages** > si un encadré rouge apparaît, appuie sur **Autoriser l'arrière-plan**. Sans ça, Android peut retarder les rappels.

**Mise à jour** : relance l'étape 7, puis installe le nouvel APK par-dessus l'ancien. Les données sont conservées.

### Point à vérifier pour ta fille (12 ans)

Un compte Google de moins de 13 ans est en général un compte **supervisé par Family Link**. Je n'ai pas pu vérifier comment Family Link se comporte précisément avec une appli installée hors Play Store ni avec la connexion Google dans une appli tierce. Il est possible que :

- l'installation d'un APK soit bloquée ou demande ton approbation dans l'appli Family Link ;
- la connexion « Se connecter avec Google » demande ton approbation.

Si ça bloque, dis-moi exactement le message affiché et on trouvera la solution.

## 9. Premier lancement

**Toi en premier :**

1. **Se connecter avec Google** > ton prénom > **Créer notre famille**.
2. L'appli crée automatiquement un agenda « Famille », une liste « Courses » et une liste « À faire ».
3. **Plus** > **Famille** > **Code parent** > **Envoyer** à ta femme (SMS, WhatsApp).
4. **Code enfant** > donne-le à ta fille.

**Ta femme et ta fille :** installer, se connecter avec leur compte Google, **J'ai un code d'invitation**, saisir le code.

**Ensuite, choisis ce que voit ta fille :** **Plus** > **Famille** > à côté de son nom, **Ce qu'elle/il voit**. Par défaut, elle ne voit **aucun** agenda ni aucune liste : tu ouvres un par un ce que tu veux. Les recettes, le planning des repas, les anniversaires et les tâches sont visibles par toute la famille, sauf les idées cadeaux de son propre anniversaire, qui lui restent toujours cachées.

---

## Utiliser Google Agenda

**Afficher vos agendas Google dans l'appli** (Plus > Agendas et Google Agenda > Partager un de mes agendas Google) :
chaque parent choisit sur **son** téléphone ses agendas Google à partager. L'appli recopie leurs événements (un an à venir) dans Familly toutes les 15 minutes environ. Ils restent modifiables uniquement dans Google Agenda.

**Voir les agendas Familly dans Google Agenda** (même écran, section du bas) :

1. Sur un ordinateur, va sur https://calendar.google.com > à gauche **Autres agendas** > **+** > **Créer un agenda** > nom : `Familly`.
2. Sur le téléphone, attends quelques minutes que l'agenda apparaisse, puis dans l'appli choisis-le comme destination et coche les agendas Familly à copier.
3. Chacun fait ce réglage sur son propre téléphone, avec son propre compte.

N'utilise pas ton agenda principal comme destination : en désactivant la copie, l'appli supprime les événements qu'elle y a copiés, il vaut mieux qu'ils soient isolés.

## Ce qu'il faut savoir (limites assumées)

- **Délai des notifications « nouveautés »** : quand ta femme ajoute du lait à la liste, tu es prévenu en 15 à 30 minutes environ, pas instantanément. C'est le prix du fonctionnement sans serveur (gratuit, rien à maintenir). Les **rappels d'événements**, eux, sont à l'heure exacte.
- **Agendas Google partagés** : ils sont recopiés depuis le téléphone de leur propriétaire. Si ce téléphone est éteint plusieurs jours, ils ne se mettent plus à jour.
- **Import de recettes** : fonctionne avec les sites qui publient la recette au format standard (Marmiton, 750g, CuisineAZ, Journal des Femmes et la plupart des blogs). Vérifie toujours les ingrédients après import.
- **Tri par rayon** : automatique par mots-clés. Si un article est mal classé, touche-le et change son rayon : la correction est retenue pour toute la famille.
- **Ta fille** ne peut ni créer ni supprimer d'agenda ou de liste, ni partager ses propres agendas Google. Elle peut ajouter des événements dans les agendas que tu lui as ouverts et ajouter/cocher des articles dans ses listes.
