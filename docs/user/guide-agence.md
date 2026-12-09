# Manuel utilisateur agence — LocaVite

Ce guide concerne les utilisateurs ayant le rôle `AGENCE` ou `ADMIN` sur les écrans agence.

## 1. Accès

Les comptes agence sont créés ou activés par un administrateur. Après connexion sur `/login`, les accès agence apparaissent dans « Mon espace » :

- gestion de la flotte ;
- ajout d'un véhicule ;
- réservations ;
- paiements ;
- maintenance ;
- tarifs ;
- ventes ;
- tableau de bord.

## 2. Accéder à la flotte

Ouvrez `/admin/fleet` ou `/admin/vehicles`.

L'écran affiche les véhicules avec :

- statut ;
- localisation ;
- prochaine réservation ;
- kilométrage ;
- maintenance ;
- revenus ;
- taux d'occupation.

Les filtres permettent de rechercher par statut, catégorie et ville.

![Flotte](images/fleet-placeholder.png)

*Capture à remplacer par une flotte alimentée.*

## 3. Ajouter un véhicule

Ouvrez `/admin/vehicles/new`.

Renseignez les informations suivantes :

1. identité : marque, modèle, année, catégorie ;
2. caractéristiques : carburant, transmission, places ;
3. matricule ;
4. prix journalier et éventuellement prix de vente ;
5. localisation et ville ;
6. description ;
7. photos.

Sélectionnez une photo principale et réorganisez les images si nécessaire. Publiez le véhicule ou enregistrez-le en brouillon selon le besoin.

## 4. Modifier le statut d'un véhicule

Depuis `/admin/fleet`, utilisez la liste d'action du véhicule pour choisir un statut disponible. Les changements sont enregistrés dans l'historique.

Actions disponibles :

- consulter l'historique ;
- ajouter une maintenance ;
- déclarer un incident ;
- changer l'agence responsable, si le rôle administrateur le permet ;
- exporter la flotte en CSV.

## 5. Gérer les réservations

Ouvrez `/admin/reservations`.

Les demandes affichent le client, le véhicule, les dates, le lieu, le montant et le statut. Les actions habituelles permettent :

- confirmer une réservation ;
- modifier son état ;
- marquer une réservation comme terminée ;
- gérer les extensions ;
- télécharger le contrat ;
- consulter les cautions.

Avant validation, contrôlez les dates, les documents du client et le montant.

## 6. Gérer les paiements

Ouvrez `/admin/payments`.

La vue permet de :

- confirmer un paiement espèces ;
- consulter les reçus ;
- initier un remboursement total ou partiel ;
- télécharger les avoirs ;
- vérifier les paiements associés à une réservation.

Ne confirmez un paiement espèces qu'après encaissement réel.

## 7. Configurer les saisons et tarifs

Ouvrez `/admin/pricing`.

Fonctions disponibles :

- ajouter une saison ;
- modifier les dates et coefficients ;
- ajouter des options ;
- créer des remises ;
- simuler un prix ;
- exporter ou consulter les paramètres de tarification.

Vérifiez les chevauchements de dates et la cohérence des coefficients avant publication.

## 8. Planifier la maintenance

Ouvrez `/admin/maintenance`.

Depuis le formulaire, renseignez :

- le véhicule ;
- le type de maintenance ;
- les dates ;
- le kilométrage ;
- le coût ;
- le prestataire ;
- les documents associés ;
- les commentaires.

Les maintenances peuvent être marquées comme terminées. Consultez le calendrier pour détecter les conflits avec les réservations.

## 9. Consulter les statistiques

Ouvrez `/admin/dashboard` pour les indicateurs généraux.

Ouvrez `/admin/statistics` pour les statistiques détaillées :

- revenus ;
- réservations ;
- véhicules les plus loués ;
- meilleurs clients ;
- taux d'occupation ;
- ventes ;
- exports PDF, Excel ou CSV.

Choisissez une période avant d'exporter pour limiter les données à la plage pertinente.

## 10. Gérer les annonces de vente

Ouvrez `/admin/sale` pour consulter les annonces de l'agence.

Depuis `/admin/sale/new`, créez une annonce avec :

- un véhicule ;
- le prix ;
- la description ;
- les photos ;
- l'état ;
- les informations de contact.

Les annonces permettent de recevoir des demandes de contact ou de visite, puis de les confirmer ou reprogrammer.

## 11. Gestionnaire de la flotte et suivi IoT

Lorsque le dispositif IoT est disponible, la carte flotte peut afficher la position, les géofences et les alertes du véhicule. Les données historiques ne remplacent pas le contrôle physique du véhicule.
