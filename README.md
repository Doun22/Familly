# Familly

Application Android de gestion familiale : agenda partagé, repas et recettes, listes de courses triées par rayon, anniversaires, tâches ménagères, notifications.

**Pour installer l'appli : suis le [GUIDE.md](GUIDE.md).**

## Fonctions

| Rubrique | Ce qu'elle fait |
|---|---|
| Accueil | Programme du jour, repas, mes tâches, anniversaires à venir, état de la liste de courses |
| Agenda | Vue mois, agendas colorés et filtrables, événements récurrents, rappels. Affiche les agendas Google partagés par les parents, et peut copier les agendas de l'appli dans Google Agenda |
| Repas | Planning midi/soir de la semaine, recettes (saisie ou import par lien, aussi via « Partager » depuis le navigateur), ajustement des portions, génération de la liste de courses avec addition des quantités |
| Listes | Listes de courses, à faire et autres. Classement automatique en 14 rayons, ordre des rayons de ton magasin, mode magasin (gros caractères, écran allumé), fusion des doublons |
| Anniversaires | Âge, compte à rebours, idées cadeaux cachées à la personne fêtée |
| Tâches | Corvées récurrentes attribuées, points du mois |
| Famille | Invitations par code, rôles parent/enfant, choix de ce que voit un enfant |
| Widget | Agenda du jour et liste de courses sur l'écran d'accueil |

Notifications : rappels d'événements, nouveaux événements et articles ajoutés par les autres, anniversaires J-7 et jour J, tâches du jour, « penser à décongeler » la veille au soir, résumé du matin. Chacune se désactive dans Réglages.

## Architecture

- Kotlin, Jetpack Compose, Material 3. Android 8.0 minimum.
- Firebase Authentication (connexion Google) et Cloud Firestore (synchro temps réel, hors ligne). Forfait gratuit, aucun serveur.
- Droits vérifiés côté serveur par [`firebase/firestore.rules`](firebase/firestore.rules).
- Google Agenda via les agendas du téléphone (`CalendarContract`) : pas de clé d'API ni de validation Google.
- Notifications locales produites par un travail en tâche de fond (WorkManager) et des alarmes exactes pour les rappels.

```
app/src/main/java/fr/familly/app/
  model/      modèles de données
  domain/     logique pure et testée : ingrédients, rayons, liste de courses, récurrences, import de recettes
  data/       accès Firestore, session, invitations
  calendar/   pont avec les agendas Google du téléphone
  notify/     notifications, rappels, tâche de fond
  widget/     widget d'écran d'accueil
  ui/         écrans Compose
```

## Compiler soi-même

L'APK est construit par GitHub Actions (`.github/workflows/build-apk.yml`). En local : placer `app/google-services.json`, puis `./gradlew assembleDebug`. Tests : `./gradlew testDebugUnitTest`.
