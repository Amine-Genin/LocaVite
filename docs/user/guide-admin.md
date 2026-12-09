# Manuel utilisateur administrateur — LocaVite

Ce guide concerne les utilisateurs ayant le rôle `ADMIN`.

## 1. Accès

Un compte administrateur est créé ou attribué par un administrateur habilité. Après connexion, accédez à `/admin/users` pour gérer les utilisateurs ou utilisez les autres écrans `/admin/**`.

## 2. Tableau des utilisateurs

L'écran `/admin/users` présente :

- nombre total d'utilisateurs ;
- nombre de clients ;
- nombre d'agences ;
- nombre d'administrateurs ;
- documents en attente de vérification.

Les onglets permettent de filtrer par rôle : tous, client, agence ou administrateur.

![Utilisateurs](images/admin-users-placeholder.png)

*Capture à remplacer par un environnement administrateur avec données anonymisées.*

## 3. Rechercher et filtrer

Le formulaire de recherche permet de filtrer :

- nom ;
- e-mail ;
- téléphone ;
- rôle ;
- statut actif/inactif ;
- statut des documents : aucun, en attente, validé ou rejeté.

Cliquez sur « Appliquer » puis « Réinitialiser » pour revenir à la vue complète.

## 4. Consulter un utilisateur

Sélectionnez un utilisateur pour ouvrir ses informations :

- identité ;
- e-mail ;
- téléphone ;
- rôles ;
- statut ;
- date d'inscription ;
- documents téléversés ;
- historique d'audit.

## 5. Modifier les rôles

Depuis l'utilisateur sélectionné, utilisez l'action de changement de rôle.

Rôles disponibles :

- `CLIENT` ;
- `AGENCE` ;
- `ADMIN`.

N'attribuez pas le rôle administrateur sans validation. La modification est enregistrée dans l'audit.

## 6. Activer ou désactiver un compte

Utilisez l'action de statut pour rendre le compte actif ou inactif.

- actif : accès autorisé selon les rôles ;
- inactif : connexion bloquée ou limitée selon la configuration.

Avant désactivation, vérifiez les réservations ou opérations en cours pour éviter une rupture de service.

## 7. Vérifier les documents

Depuis la fiche utilisateur ou l'écran documents, consultez les fichiers associés : CIN, permis ou passeport.

Pour chaque document :

1. ouvrir le fichier ;
2. vérifier lisibilité, cohérence et propriété ;
3. comparer les données OCR aux informations du profil ;
4. accepter ou rejeter le document ;
5. enregistrer le motif de rejet si nécessaire.

Ne téléchargez ni ne partagez les documents hors des environnements autorisés.

## 8. Modération

La modération couvre notamment :

- comptes suspects ;
- utilisateurs supprimés ou désactivés ;
- annonces de vente ;
- demandes de contact ou de visite ;
- véhicules en incident ;
- contenus du chatbot.

Les actions disponibles doivent être proportionnées : information, désactivation temporaire, retrait d'une annonce ou anonymisation selon la politique interne.

## 9. Consultation de l'audit

Ouvrez les journaux d'administration ou l'audit de l'utilisateur.

Chaque événement doit permettre de vérifier :

- l'action réalisée ;
- l'utilisateur concerné ;
- l'acteur ayant réalisé l'action ;
- la date ;
- les anciennes et nouvelles valeurs, lorsque nécessaire ;
- l'identifiant de corrélation.

![Audit](images/admin-audit-placeholder.png)

*Capture à remplacer par un export ou écran d'audit anonymisé.*

## 10. Export CSV

Depuis `/admin/users`, utilisez « Exporter CSV » pour obtenir une liste des utilisateurs selon les filtres actifs.

Les exports peuvent contenir des données personnelles. Ils doivent être conservés uniquement dans un emplacement autorisé et supprimés après usage.

## 11. Anonymisation

Lorsqu'une demande RGPD ou de suppression est validée, un administrateur peut déclencher l'anonymisation de l'utilisateur concerné depuis les outils d'audit.

Avant anonymisation :

- confirmer la demande ;
- vérifier les obligations comptables ou juridiques ;
- conserver les identifiants nécessaires aux paiements et factures ;
- enregistrer l'action dans le journal ;
- éviter toute exportation du fichier après anonymisation.

## 12. Supervision

Les administrateurs peuvent consulter :

- `/admin/dashboard` : indicateurs généraux ;
- `/admin/statistics` : revenus, ventes, réservations et occupation ;
- `/admin/audit-logs` : piste d'audit ;
- `/admin/payments` : paiements et remboursements ;
- `/admin/reservations` : réservations ;
- `/actuator/health` : santé technique réservée.
