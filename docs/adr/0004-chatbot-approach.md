# ADR 0004 — Approche du Chatbot FAQ (Similarité hybride)

- **Statut :** Accepté
- **Date :** 2026

## 📋 Contexte

Les utilisateurs de LocaVite posent fréquemment des questions sur les réservations, les moyens de paiement (CMI, espèces), les annulations, la vente de véhicules et les documents requis, en français, anglais ou arabe. Nous voulons offrir une réponse instantanée 24/7 tout en garantissant l'exactitude des informations métier et la possibilité d'escalader vers un agent humain.

## ✅ Décision

Nous choisissons un **moteur FAQ déterministe basé sur la similarité textuelle hybride** (`ChatbotService` utilisant `CosineSimilarity` et `JaroWinklerSimilarity` d'Apache Commons Text), avec normalisation Unicode (suppression des accents et diacritiques arabes), filtrage de *stopwords* FR/EN/AR, un seuil de confiance de `0.35`, et une escalade automatique (`INTENT_ESCALATION`) vers email/WhatsApp en cas d'incertitude.

## ⚖️ Conséquences

### Conséquences positives

- **Zéro hallucination** : les réponses proviennent exclusivement de la base FAQ validée (`FaqEntryRepository`).
- **Latence très faible (< 50 ms)** et **aucun coût d'inférence** (pas d'appel à un LLM externe).
- **Support trilingue natif (FR / EN / AR)** avec détection automatique de la langue.
- **Traçabilité complète** : chaque échange est persisté dans `ChatbotConversationRepository` pour alimenter les statistiques admin.

### Conséquences négatives

- **Compréhension limitée aux formulations proches de la FAQ** : les questions très complexes ou hors contexte déclenchent l'escalade.
- **Maintenance de la base FAQ** : nécessite d'enrichir régulièrement les entrées FAQ et leurs mots-clés.

## 🔎 Alternatives considérées

### LLM externe (OpenAI / Gemini API)

Très bonne compréhension du langage naturel, mais coût par token, latence réseau plus élevée, dépendance à une API externe et risque d'hallucination sur les conditions contractuelles.

### RASA / Dialogflow

Frameworks complets de NLU, mais ajoutent une complexité d'infrastructure et de configuration disproportionnée par rapport au besoin FAQ du projet.
