# Manuel utilisateur client — LocaVite

Ce guide explique les actions disponibles pour un compte de type `CLIENT`.

## 1. Se connecter ou créer un compte

Ouvrez `http://localhost:4200/register` pour créer un compte client.

Renseignez :

- prénom et nom ;
- numéro de téléphone marocain ;
- adresse e-mail ;
- mot de passe ;
- confirmation du mot de passe ;
- acceptation des conditions d'utilisation.

Le mot de passe doit contenir au moins 8 caractères, une majuscule et un chiffre.

![Inscription](images/register.png)

*Capture réelle de l'écran d'inscription.*

Pour une connexion ultérieure, ouvrez `/login` et saisissez l'e-mail et le mot de passe. L'option « Rester connecté » est disponible sur l'appareil personnel.

![Connexion](images/login.png)

*Capture réelle de l'écran de connexion.*

## 2. Compléter son profil

Depuis « Mon espace », ouvrez `/profile`. Le profil permet de modifier :

- nom et prénom ;
- numéro de téléphone ;
- canal de notification : SMS, WhatsApp, e-mail ou aucun ;
- langue préférée : français, arabe ou anglais ;
- activation ou désactivation des notifications.

Les coordonnées lisibles dans la section « Informations » ne sont pas toutes modifiables depuis ce formulaire.

## 3. Téléverser ses documents

Dans `/profile`, section « Documents », téléversez :

- une Carte Nationale d'Identité ;
- un permis de conduire ;
- éventuellement un passeport.

Formats attendus : images JPG/JPEG/PNG/WEBP ou PDF selon les restrictions affichées. Après l'envoi, le statut passe à `PENDING`, puis est traité par OCR et vérifié par une agence ou un administrateur.

Ne téléversez que des documents dont vous êtes propriétaire. Les fichiers contenant des données sensibles doivent être vérifiés après téléchargement puis retirés si une erreur est détectée.

## 4. Rechercher un véhicule

Ouvrez `/vehicles`.

Utilisez les filtres disponibles : marque, catégorie, ville, carburant, transmission, nombre de places, prix et dates. Le résultat peut être trié et consulté sous forme de cartes.

![Catalogue](images/vehicles.png)

*Capture réelle du catalogue, sans données backend dans la prévisualisation locale.*

Ouvrez une carte pour consulter :

- les photos ;
- les caractéristiques ;
- le prix par jour ;
- les dates indisponibles ;
- les véhicules similaires ;
- l'historique public lorsqu'il existe.

## 5. Créer une réservation

Sur la fiche `/vehicles/:id`, choisissez « Réserver ». L'écran `/reservation/:vehicleId` contient cinq étapes :

1. choisir les dates ;
2. choisir les lieux de prise en charge et de retour ;
3. sélectionner GPS, siège bébé ou conducteur supplémentaire ;
4. vérifier le récapitulatif ;
5. accepter les CGV et confirmer.

Le système vérifie automatiquement la disponibilité et calcule le montant. Une réservation ne peut être confirmée que si les documents requis ont été validés.

En cas de message « documents requis », retournez dans `/profile` et téléversez les documents.

![Réservation](images/reservation-placeholder.png)

*Capture à remplacer par une capture du parcours complet sur environnement avec données.*

## 6. Payer

Après création de la réservation, accédez à `/payment/:reservationId`.

Les moyens possibles dépendent de la configuration :

- paiement CMI en ligne ;
- paiement espèces en agence ;
- paiement espèces à la livraison.

Pour CMI, suivez les instructions de la passerelle puis attendez la redirection vers la page de succès ou d'échec. Ne relancez pas plusieurs fois le paiement si la confirmation est déjà en cours.

Les reçus, factures et avoirs sont téléchargeables depuis l'espace paiement et les écrans de réservation.

## 7. Gérer ses réservations

Ouvrez `/my-reservations`.

Les onglets permettent de consulter les réservations à venir, en cours, passées ou annulées. Depuis une réservation :

- consulter les détails ;
- télécharger le contrat ;
- ouvrir le paiement ;
- demander une annulation lorsque le statut le permet ;
- consulter les extensions.

## 8. Suivre ses paiements

Ouvrez `/my-payments`.

Cette vue permet de consulter les paiements, reçus, factures et éventuels remboursements. Les erreurs CMI affichent une page dédiée et proposent un nouveau parcours.

## 9. Acheter un véhicule

Ouvrez `/sale` pour parcourir les annonces.

Depuis `/sale/:id`, consultez :

- les informations du véhicule ;
- les photos ;
- le prix ;
- l'historique du véhicule ;
- les garanties ou documents associés ;
- les options de contact et demande de visite.

Une demande de contact ou de visite enregistre les coordonnées fournies et déclenche un suivi par l'agence. Cette demande ne constitue pas une réservation d'achat.

![Annonces de vente](images/sale-placeholder.png)

*Capture à remplacer par une capture avec annonces de démonstration.*

## 10. Utiliser les services d'aide

Le chatbot est accessible depuis le bouton flottant. Il répond aux questions fréquentes en français, anglais ou arabe. Pour les situations non couvertes, utilisez l'escalade proposée.

Les notifications push peuvent être activées depuis `/profile` si le navigateur demande l'autorisation.

## FAQ

**Pourquoi ma réservation est-elle bloquée ?**  
Vérifiez que vos documents sont présents et validés, que les dates sont disponibles et que les CGV ont été acceptées.

**Pourquoi mon paiement CMI échoue-t-il ?**  
Ne modifiez pas l'adresse du paiement et attendez la confirmation. Si l'échec persiste, utilisez les relevés bancaires ou contactez l'agence.

**Comment annuler ?**  
Ouvrez « Mes réservations », sélectionnez la réservation et utilisez la fonction d'annulation si elle est active.

**Puis-je changer mes informations ?**  
Oui depuis `/profile`. Certaines données sensibles peuvent nécessiter une vérification.

**Mes documents sont rejetés : que faire ?**  
Téléversez une nouvelle image lisible, sans reflet ni découpe.
