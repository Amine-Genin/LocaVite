# Documentation de l'API REST

## Accès

- Swagger UI local : `http://localhost:8082/swagger-ui.html`
- OpenAPI JSON local : `http://localhost:8082/v3/api-docs`
- Spécification versionnée : [openapi.json](../api/openapi.json)
- Profil staging : la base peut être `/api`, derrière le reverse proxy HTTPS.

## Authentification

Les endpoints protégés utilisent `Authorization: Bearer <access-token>`. Le mécanisme expose également une authentification par cookie refresh pour les sessions, ainsi que le jeton CSRF `X-XSRF-TOKEN` lorsque celui-ci est activé.

## Familles d'endpoints

| Domaine | Préfixes principaux |
|---|---|
| Authentification | `/api/auth/**`, `/api/users/me/**` |
| Catalogue | `/api/vehicles/**`, `/api/brands`, `/api/categories` |
| Réservation | `/api/reservations/**`, `/api/seasons/**`, `/api/admin/**/pricing` |
| Paiement | `/api/payments/**`, `/api/public/invoices/**` |
| Vente | `/api/sale-listings/**`, `/api/visit-requests/**` |
| Administration | `/api/admin/**` |
| Documents/OCR | `/api/users/me/documents/**`, `/api/ocr/**` |
| Notifications | `/api/push/**`, `/api/notifications/**` |
| IA et innovation | `/api/chatbot/**`, `/api/recommendations/**`, `/api/iot/**` |

## Conventions HTTP

- `GET` : lecture.
- `POST` : création, action ou calcul.
- `PUT`/`PATCH` : modification.
- `DELETE` : suppression logique ou physique selon l'entité.
- `200` : succès avec ressource ou état.
- `201` : ressource créée.
- `400` : erreur de validation.
- `401` : authentification absente ou invalide.
- `403` : autorisation insuffisante.
- `404` : ressource absente.
- `409` : conflit métier ou état incompatible.
- `429` : dépassement du rate limit.
- `500` : erreur serveur sans détail sensible.

## Exemple

```http
GET /api/vehicles/search?q=duster&page=0&size=20
Authorization: Bearer eyJ...
Accept: application/json
```

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0
}
```

## Contrats générés

La spécification OpenAPI doit être exportée après les modifications de contrôleurs. Depuis le backend démarré :

```powershell
Invoke-WebRequest http://localhost:8082/v3/api-docs -OutFile docs/api/openapi.json
```
