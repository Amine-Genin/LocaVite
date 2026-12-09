# Conventions de code

## Principes généraux

- privilégier les noms explicites aux commentaires ;
- conserver les frontières des modules métier ;
- éviter les dépendances circulaires ;
- ne pas exposer les entités JPA dans les réponses REST ;
- conserver les validations au niveau des DTO ;
- centraliser les règles métier dans les services ;
- ne pas ajouter de secrets dans le dépôt.

## Java / Spring Boot

- Java 21 ;
- classes sous `ma.locavite.<module>` ;
- contrôleurs REST séparés des services ;
- services injectés par constructeur ;
- DTO suffixés `Request`, `Response` ou `Dto` selon le domaine ;
- entités JPA dans `domain` ;
- repositories dans `repository` ;
- exceptions métier dans `common/exception` ou le module concerné ;
- Bean Validation sur les entrées publiques ;
- transactions sur les opérations modifiant plusieurs ressources ;
- `@Async` uniquement lorsqu'un état asynchrone est traité.

Exemple de responsabilité :

```text
controller -> service -> repository -> entity
controller -> dto
service -> policy/mapper/integration
```

## TypeScript / Angular

- Angular standalone ou composants conformes aux patterns existants ;
- services pour les appels HTTP ;
- modèles explicites dans `features/*/models` ;
- RxJS avec souscriptions gérées ou opérateurs dédiés ;
- signalements ou observables uniquement lorsque cohérents avec l'existant ;
- routes avec guards ;
- traductions dans les fichiers i18n ;
- formatage via Prettier ;
- lint obligatoire avant toute Pull Request.

## SQL / migrations

- une migration Flyway par changement d'architecture ;
- format `V<number>__<description>.sql` ;
- jamais modifier une migration déjà livrée ;
- ajouter des contraintes et index plutôt que laisser les règles aux seules applications ;
- nommer explicitement les clés étrangères et contraintes.

## Markdown

- Markdown UTF-8 ;
- diagrammes Mermaid lorsque possibles ;
- liens relatifs ;
- sections courtes ;
- ne pas dupliquer une information qui peut devenir obsolète.

## Qualité

Avant une Pull Request :

```powershell
cd backend
mvn clean verify

cd ../frontend
npm ci
npm run lint
npm run test:ci
npm run build
```
