# Support de Soutenance — Innovations LocaVite

Ce document structure les **slides de présentation** et les **scripts de démonstration vidéo (2 min par innovation)** pour la soutenance du projet LocaVite.

---

## Partie 1 : Plan des Slides (PowerPoint / Google Slides)

1. **Slide 1 — Titre** : *LocaVite : Plateforme intelligente de location et vente de véhicules* (Équipe, Master M2I, 2026).
2. **Slide 2 — Problématique & Vision** : Pourquoi intégrer de l'IA/IoT dans une plateforme automobile marocaine ? (vérification d'identité, support 24/7, juste prix en MAD, sécurité de flotte).
3. **Slide 3 — Architecture Globale** : Monolithe modulaire Spring Boot 3 + Microservice Python FastAPI (ML) + Frontend Angular PWA + PostgreSQL/Redis/MinIO.
4. **Slide 4 — Innovation 1 : OCR Permis & CIN (Tess4J)** : Pipeline d'extraction, validation croisée, souveraineté des données, métriques.
5. **Slide 5 — Innovation 2 : Chatbot FAQ Multilingue (FR/EN/AR)** : Similarité hybride Cosinus + Jaro-Winkler, seuil 0.35, escalade WhatsApp/Email.
6. **Slide 6 — Innovation 3 : Machine Learning — Estimation de Prix** : Dataset marocain (`used_cars.csv`), comparaison LinearRegression / RandomForest / XGBoost (`MAE < 15 %`), Circuit Breaker Resilience4j.
7. **Slide 7 — Innovation 4 : Suivi GPS & IoT de Flotte** : Authentification `X-Device-Token` hashé, Geofencing, alertes vitesse/immobilisation, carte Leaflet/OpenStreetMap.
8. **Slide 8 — Qualité, Sécurité & CI/CD** : Tests unitaires/E2E (Cypress), SonarCloud, Trivy, OWASP Dependency-Check.
9. **Slide 9 — Limites, Perspectives & Conclusion** : Évolutions futures (OpenCV deskew, RAG, MQTT/WebSockets, réentraînement continu).

---

## Partie 2 : Scripts de Démonstration Vidéo (2 min / innovation)

### 1. Démo OCR Permis & CIN (2 min)
- **0:00–0:25** : Présentation du besoin (éviter la saisie manuelle lors de l'inscription).
- **0:25–1:15** : Connexion sur le profil client Angular, upload d'une image de CIN/Permis, appel à `OcrController` → `Tess4jOcrEngine`.
- **1:15–1:45** : Affichage des champs extraits dans `OcrResultComponent`, score de confiance et validation croisée.
- **1:45–2:00** : Conclusion sur la confidentialité (traitement local sans API cloud).

### 2. Démo Chatbot FAQ Multilingue (2 min)
- **0:00–0:20** : Ouverture du widget `ChatbotWidgetComponent` en bas à droite de l'écran.
- **0:20–1:00** : Test d'une question en français (*"Comment annuler une réservation ?"*), puis en anglais et en arabe, avec réponses instantanées et *quick replies*.
- **1:00–1:40** : Test d'une question hors-FAQ (score < `0.35`) → déclenchement de l'escalade (`ESCALATION`) vers un agent.
- **1:40–2:00** : Aperçu des statistiques de conversation côté admin.

### 3. Démo ML Estimation de Prix (2 min)
- **0:00–0:30** : Présentation du microservice FastAPI (`ml/app/main.py`) et du dataset marocain (`used_cars.csv`).
- **0:30–1:15** : Saisie d'un véhicule dans le formulaire de vente Angular (ex. Dacia Duster 2022, 55 000 km, Diesel, Casablanca) → appel `POST /ml/estimate`.
- **1:15–1:45** : Affichage du prix estimé en MAD, de la fourchette min/max et de l'importance des variables.
- **1:45–2:00** : Mention du Circuit Breaker Resilience4j (fallback heuristique si le service ML est coupé).

### 4. Démo Suivi GPS & IoT (2 min)
- **0:00–0:25** : Ouverture de la vue « Carte IoT » (Leaflet + OpenStreetMap) dans le dashboard flotte.
- **0:25–1:10** : Génération d'un token boîtier (`POST /api/admin/fleet/{id}/device`) et simulation de position (`POST /api/iot/simulate`).
- **1:10–1:45** : Configuration d'un geofence (`PUT /api/admin/fleet/{id}/geofence`) et déclenchement d'une alerte `GEOFENCE_EXIT` / `SPEED_LIMIT`.
- **1:45–2:00** : Conclusion sur la purge automatique (rétention 6 mois).
