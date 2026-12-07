# Innovations Techniques — LocaVite

Ce document présente les fonctionnalités innovantes intégrées à la plateforme **LocaVite** (location et vente de véhicules au Maroc) en vue de la soutenance. Chaque innovation répond à un besoin métier concret : automatisation de la vérification d'identité, assistance client multilingue 24/7, estimation intelligente des prix de vente et suivi de flotte en temps réel.

---

## 1. Reconnaissance Optique de Caractères (OCR) — Permis & CIN

### Description
Le module OCR permet d'extraire automatiquement les informations d'identité (nom, prénom, numéro de document, date de naissance, date d'expiration) à partir des images de **Carte Nationale d'Identité (CIN)** et de **Permis de conduire** téléversées par les clients lors de leur inscription ou de la complétion de leur profil.

### Architecture technique
- **Backend (`ma.locavite.ocr`)** :
  - `OcrController` : expose les endpoints d'analyse et de validation.
  - `OcrService` & `OcrValidationService` : orchestrent le prétraitement d'image, l'extraction de texte et la validation croisée avec les données saisies par l'utilisateur.
  - `Tess4jOcrEngine` : implémentation de l'interface `OcrEngine` s'appuyant sur **Tess4J** (wrapper Java autour de **Tesseract OCR 4/5**), avec calcul d'un score de confiance moyen par mot.
- **Frontend (`frontend/src/app/features/profile/ocr-result/`)** :
  - `OcrResultComponent` & `OcrService` : affichent les champs extraits, le statut de validation (`OcrValidationStatus`) et permettent à l'utilisateur de confirmer ou corriger les données avant soumission.

### Choix technologiques et justifications
- **Tesseract OCR (via Tess4J)** : solution open-source, sans coût de licence ni dépendance à une API cloud payante, exécutable localement dans le conteneur backend.
- **Interface `OcrEngine` découplée** : permet de basculer ultérieurement vers un fournisseur cloud (Google Cloud Vision, AWS Textract) sans modifier la logique métier.
- Voir [ADR 0003 — Utiliser Tesseract pour l'OCR](adr/0003-use-tesseract-for-ocr.md).

### Démonstration
- *Captures d'écran à placer dans `docs/images/ocr-upload.png` et `docs/images/ocr-result.png`.*
- Flux : Upload d'une image CIN/Permis → Prétraitement & extraction Tesseract → Affichage du résultat et validation croisée dans le profil client.

### Métriques
- **Temps de traitement moyen** : ~1,2 s à 2,5 s par document (image standard).
- **Seuil de confiance** : calculé mot par mot via `Tess4jOcrEngine.estimateWordConfidence`.
- **Taux de couverture tests** : tests unitaires et d'intégration backend (`OcrService`, `OcrValidationService`, `Tess4jOcrEngine`) + tests unitaires Angular (`ocr-result.component.spec.ts`, `ocr.service.spec.ts`).

### Limites et perspectives
- **Limites** : sensibilité aux reflets, au flou et aux documents inclinés ; prise en charge limitée de l'arabe manuscrit.
- **Perspectives** : ajout d'un redressement automatique (deskew) via OpenCV et possibilité de fallback vers une API cloud pour les documents à faible confiance.

---

## 2. Chatbot FAQ Multilingue (FR / EN / AR)

### Description
Un assistant conversationnel intégré directement dans l'interface web sous forme de widget flottant. Il répond instantanément aux questions fréquentes (réservation, paiement, annulation, prolongation, vente, documents requis) en **français, anglais et arabe**, et propose une escalade vers un agent humain (email / WhatsApp) si la question dépasse sa base de connaissances.

### Architecture technique
- **Backend (`ma.locavite.chatbot`)** :
  - `ChatbotController` : endpoints de conversation, historique, statistiques (`ChatbotStatsResponse`) et escalade (`ChatbotEscalateRequest`).
  - `ChatbotService` : moteur NLP léger combinant normalisation Unicode (suppression des accents français et des diacritiques arabes), filtrage des *stopwords* FR/EN/AR, et calcul de similarité hybride (**Cosine Similarity** + **Jaro-Winkler Similarity** via `org.apache.commons.text`).
  - Seuil de confiance : `CONFIDENCE_THRESHOLD = 0.35`. En dessous, le chatbot déclenche l'intention `ESCALATION`.
  - `ChatbotConversationRepository` & `FaqEntryRepository` : persistance des échanges et des entrées FAQ.
- **Frontend (`frontend/src/app/shared/components/chatbot-widget/`)** :
  - `ChatbotWidgetComponent` : bulle de chat interactive avec suggestions rapides (*quick replies*, max 3) et bouton d'escalade.

### Choix technologiques et justifications
- **Approche hybride Cosinus + Jaro-Winkler sur base FAQ** : déterministe, rapide (< 50 ms), sans coût d'API LLM externe, sans risque d'hallucination sur les politiques tarifaires ou légales, et 100 % compatible avec le support trilingue FR/EN/AR.
- Voir [ADR 0004 — Approche du Chatbot FAQ](adr/0004-chatbot-approach.md).

### Démonstration
- *Captures d'écran à placer dans `docs/images/chatbot-widget.png` et `docs/images/chatbot-escalation.png`.*

### Métriques
- **Latence de réponse** : < 50 ms côté serveur.
- **Seuil de confiance** : `0.35` (hybride Cosinus + Jaro-Winkler).
- **Couverture linguistique** : 3 langues (FR, EN, AR) avec détection automatique de la langue.

### Limites et perspectives
- **Limites** : ne gère pas les conversations multi-tours complexes hors FAQ.
- **Perspectives** : intégration d'embeddings sémantiques légers ou d'un RAG (Retrieval-Augmented Generation) sur la documentation interne.

---

## 3. Machine Learning — Estimation de Prix & Recommandation

### Description
Un microservice Python indépendant (**FastAPI + scikit-learn + XGBoost**) estime le prix juste d'un véhicule d'occasion sur le marché marocain (en MAD) à partir de ses caractéristiques (marque, modèle, année, kilométrage, carburant, transmission, catégorie, ville). Il fournit également une fourchette de prix, un indice de confiance et l'importance des variables (*feature importance*).

### Architecture technique
- **Microservice ML (`ml/`)** :
  - `app/main.py` : API FastAPI exposant `GET /health`, `POST /ml/estimate` et `POST /ml/retrain` (réentraînement à chaud).
  - `training/preprocess.py` & `training/train.py` : génération/chargement du dataset (`ml/training/data/used_cars.csv`), feature engineering (`age_vehicule`, `km_par_an`), pipeline scikit-learn (`OneHotEncoder` + `StandardScaler`), comparaison automatique de `LinearRegression`, `RandomForest` et `XGBoost`.
- **Intégration Backend Spring Boot** :
  - Appel HTTP via `RestClient` vers `ml.pricing.base-url` (`http://localhost:8000` ou `http://ml-service:8000` sous Docker).
  - Résilience assurée par **Resilience4j** (`@CircuitBreaker(name = "mlPricing")`) avec **fallback heuristique automatique** si le microservice ML est indisponible.

### Choix technologiques et justifications
- **Microservice Python dédié (FastAPI)** : permet d'exploiter l'écosystème Data Science Python (`scikit-learn`, `xgboost`, `pandas`, `joblib`) tout en gardant le monolithe modulaire Java/Spring Boot propre.
- **Sélection automatique du meilleur modèle** : comparaison systématique sur MAE, MAE %, RMSE et R² avec objectif `MAE < 15 %`.
- Voir [ADR 0005 — Choix du modèle ML](adr/0005-ml-model-choice.md) et [Documentation du Dataset ML](../ml/docs/dataset.md).

### Démonstration
- *Captures d'écran à placer dans `docs/images/ml-estimate.png`.*

### Métriques
- **Critère d'acceptation du modèle** : `MAE < 15 %` sur le jeu de test (split 80/20).
- **Taille du dataset initial** : 400 véhicules représentatifs du marché marocain (`used_cars.csv`).
- **Tests** : `ml/tests/test_ml_service.py` (pytest) + tests d'intégration Spring Boot avec circuit breaker.

### Limites et perspectives
- **Limites** : dataset initial synthétique calibré sur le marché marocain.
- **Perspectives** : réentraînement périodique sur les transactions réelles de LocaVite via `/ml/retrain` et enrichissement avec l'historique d'entretien.

---

## 4. Suivi GPS & IoT de la Flotte

### Description
Module de télémétrie permettant aux agences et administrateurs de suivre en temps réel la position de leurs véhicules sur une carte interactive, de consulter l'historique des trajets et de recevoir des alertes automatiques (sortie de zone géographique / *geofencing*, excès de vitesse, immobilisation prolongée).

### Architecture technique
- **Backend (`docs/iot-tracking.md`)** :
  - Enregistrement sécurisé des boîtiers (`POST /api/admin/fleet/{vehicleId}/device`) avec token généré une seule fois et stocké sous forme de **hash** côté serveur.
  - Ingestion des positions (`POST /api/iot/location` avec header `X-Device-Token`) : validation des coordonnées, vitesse (0–500 km/h) et cohérence temporelle.
  - Détection d'alertes : `GEOFENCE_EXIT` (cercle configurable via `PUT /api/admin/fleet/{vehicleId}/geofence`), `SPEED_LIMIT` (> 120 km/h par défaut), `STATIONARY` (2 positions espacées d'au moins 30 min, < 25 m, vitesse ≤ 5 km/h).
  - Simulateur intégré (`POST /api/iot/simulate`) et purge automatique des positions > 6 mois via cron quotidien à 03:30 (`IOT_RETENTION_CRON`).
- **Frontend** :
  - Vue **« Carte IoT »** dans la gestion de flotte utilisant **Leaflet** et les tuiles **OpenStreetMap**.

### Choix technologiques et justifications
- **Authentification par `X-Device-Token` hashé** : léger pour des boîtiers embarqués (pas de flux OAuth complexe) tout en garantissant la révocation immédiate et la sécurité.
- **Leaflet + OpenStreetMap** : solution cartographique open-source sans clé API payante.

### Démonstration
- *Captures d'écran à placer dans `docs/images/iot-map.png`.*

### Limites et perspectives
- **Limites** : ingestion HTTP REST (adaptée à des intervalles de quelques secondes/minutes).
- **Perspectives** : passage à un broker MQTT pour l'ingestion haute fréquence et WebSockets/SSE pour le rafraîchissement temps réel côté navigateur.
