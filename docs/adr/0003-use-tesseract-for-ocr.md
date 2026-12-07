# ADR 0003 — Utiliser Tesseract (Tess4J) pour l'OCR

- **Statut :** Accepté
- **Date :** 2026

## 📋 Contexte

LocaVite doit vérifier l'identité des locataires (Carte Nationale d'Identité — CIN — et permis de conduire) lors de l'inscription ou de la réservation. La saisie manuelle est source d'erreurs et ralentit le parcours utilisateur. Nous avons besoin d'un moteur OCR capable d'extraire automatiquement les champs clés depuis des images téléversées, dans un contexte académique avec un budget nul pour les API cloud.

## ✅ Décision

Nous choisissons **Tesseract OCR (version 4/5)** intégré au backend Java/Spring Boot via la bibliothèque **Tess4J** (`Tess4jOcrEngine`), derrière une interface métier `OcrEngine`.

## ⚖️ Conséquences

### Conséquences positives

- **Coût nul** : solution 100 % open-source, sans facturation à la requête.
- **Souveraineté et confidentialité des données** : les documents d'identité (CIN, permis) restent sur notre infrastructure et ne transitent pas par des API tierces.
- **Intégration directe** : exécution dans le conteneur backend sans service externe supplémentaire à maintenir.
- **Évolutivité** : l'abstraction `OcrEngine` permet de remplacer ou compléter Tess4J ultérieurement sans impacter `OcrService` ni les contrôleurs.

### Conséquences négatives

- **Précision dépendante de la qualité d'image** : les reflets, le flou ou une mauvaise luminosité réduisent le score de confiance.
- **Dépendance native** : nécessite la présence des bibliothèques natives Tesseract et des fichiers `tessdata` dans l'image Docker.

## 🔎 Alternatives considérées

### Google Cloud Vision / AWS Textract

Excellente précision sur les documents complexes, mais coût par page, nécessité de gérer des clés API cloud et transfert de données personnelles sensibles hors de l'infrastructure locale.

### EasyOCR / PaddleOCR (microservice Python)

Bonne précision, notamment sur l'arabe, mais imposerait l'ajout d'un second microservice Python lourd (PyTorch) et augmenterait l'empreinte mémoire de la stack Docker.
