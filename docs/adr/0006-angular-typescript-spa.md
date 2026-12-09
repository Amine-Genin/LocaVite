# ADR 0006 — Angular pour la SPA

- **Statut :** Accepté
- **Date :** 2026

## Contexte

LocaVite nécessite une interface riche pour les clients, agences et administrateurs : catalogue filtrable, formulaires multi-étapes, tableaux, cartes, graphiques, PWA, internationalisation et nombreux composants réutilisables.

Le frontend doit respecter des versions reproductibles et s'intégrer à Spring Security et aux API REST `/api`.

## Décision

Nous utilisons Angular 20 avec TypeScript 5.8, Angular Material, RxJS, Angular Service Worker, Chart.js, Leaflet et Cypress.

Les applications sont organisées en :

- `core` : authentification, guards, interceptors et services transverses ;
- `features` : écrans métier ;
- `shared` : composants et utilitaires partagés ;
- assets i18n pour français, anglais et arabe.

## Conséquences

- architecture fortement structurée et typée ;
- formateurs, guards et interceptors adaptés aux API REST ;
- PWA et mode hors ligne ;
- tests unitaires Jasmine/Karma et E2E Cypress ;
- consommation de services HTTP centralisée.

Le coût est une courbe d'apprentissage plus élevée et un build plus lourd qu'une bibliothèque plus légère.

## Alternatives

- React : populaire et flexible, mais moins prescriptif pour un projet équipe ;
- Vue : léger et accessible, mais moins cohérent avec l'intégration académique Angular demandée ;
- serveur rendu par Spring Thymeleaf : plus simple pour des écrans classiques, mais moins adapté aux interactions riches et à la PWA.
