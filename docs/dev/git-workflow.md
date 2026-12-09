# Workflow Git

## Branches

- `main` : branche stable et livrable ;
- `develop` : intégration continue si elle est active ;
- `feature/DGL-<numero>-<objet>` : nouvelle fonctionnalité ;
- `fix/DGL-<numero>-<objet>` : correction ;
- `hotfix/<objet>` : correction urgente ;
- `docs/<objet>` : documentation ;
- `chore/<objet>` : maintenance ou configuration.

Exemple :

```text
feature/DGL-808-documentation-technique
```

## Pull Request

1. Mettre à jour la branche depuis `main`.
2. Créer une branche dédiée.
3. Réaliser des commits atomiques.
4. Exécuter les tests ciblés puis le build.
5. Ouvrir une PR vers `main` ou `develop`.
6. Associer le ticket Jira.
7. Attendre les validations CI.
8. Faire relire au moins deux membres pour les livrables structurants.
9. Fusionner uniquement après le Quality Gate vert.

## Commits

Format recommandé :

```text
type(scope): description courte

corps optionnel

Refs: DGL-808
```

Types : `feat`, `fix`, `docs`, `test`, `refactor`, `ci`, `chore`, `perf`, `security`.

Exemples :

```text
feat(reservation): ajouter l'extension de durée
docs(architecture): documenter le modèle C4
fix(payment): corriger la validation du webhook CMI
```

## Relecture

La relecture doit vérifier :

- la conformité aux acceptances ;
- les régressions possibles ;
- les secrets ou données personnelles ;
- les migrations Flyway ;
- les tests ajoutés ;
- l'impact sécurité ;
- les modifications de contrat API ;
- la mise à jour de la documentation.

## Protection de branche

La branche `main` doit exiger :

- le CI Backend ;
- le CI Frontend ;
- la validation SonarCloud ;
- au moins une revue approuvée ;
- l'interdiction des push directs.
