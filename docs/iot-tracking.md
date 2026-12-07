# API de suivi IoT des véhicules

Les boîtiers GPS transmettent leur position à l'API LocaVite en HTTPS. Les endpoints agence et administration nécessitent un JWT avec le rôle `AGENCE` ou `ADMIN`; l'agence ne peut consulter que les véhicules qui lui appartiennent. Le transport HTTPS est imposé en production lorsque `SECURITY_REQUIRE_HTTPS=true`.

## Enregistrer un boîtier

Un administrateur ou l'agence propriétaire génère un token d'appareil pour un véhicule :

```http
POST /api/admin/fleet/{vehicleId}/device
Authorization: Bearer <JWT>
```

Le token est retourné une seule fois. L'enregistrer dans le boîtier de manière sécurisée. Il est stocké sous forme de hash côté serveur. Générer un nouveau token révoque immédiatement le précédent.

## Publier une position

```http
POST /api/iot/location
Content-Type: application/json
X-Device-Token: <deviceToken>

{
  "vehicleId": 17,
  "latitude": 33.5731,
  "longitude": -7.5898,
  "speedKmh": 42.5,
  "capturedAt": "2026-12-07T15:30:00Z"
}
```

Les coordonnées doivent être valides, la vitesse comprise entre 0 et 500 km/h et `capturedAt` doit être postérieur à la dernière position reçue. Les horodatages de plus de cinq minutes dans le futur ou de plus de six mois sont refusés. Une authentification de boîtier invalide renvoie `401`.

## Consulter la flotte

- `GET /api/admin/fleet/{vehicleId}/location` : dernière position.
- `GET /api/admin/fleet/{vehicleId}/track?from=2026-12-01T00:00:00Z&to=2026-12-07T23:59:59Z&limit=1000` : historique. `from` est requis, `to` est facultatif et la période ne peut dépasser six mois. La limite par défaut est 1 000, le maximum 10 000.
- `GET /api/admin/fleet/map` : dernière position de chaque véhicule de l'agence ou de la flotte administrée.
- `GET /api/admin/fleet/{vehicleId}/alerts` : alertes encore actives.

La carte apparaît dans la vue « Carte IoT » de la gestion de flotte. Elle utilise Leaflet et les tuiles OpenStreetMap, qui nécessitent un accès réseau depuis le navigateur.

## Zones et alertes

Une agence ou un administrateur configure une zone circulaire par véhicule :

```http
PUT /api/admin/fleet/17/geofence
Authorization: Bearer <JWT>
Content-Type: application/json

{
  "centerLatitude": 33.5731,
  "centerLongitude": -7.5898,
  "radiusMeters": 5000
}
```

La sortie de ce cercle déclenche `GEOFENCE_EXIT`. Une vitesse supérieure à `IOT_SPEED_LIMIT_KMH` (120 km/h par défaut) déclenche `SPEED_LIMIT`. `STATIONARY` est déclenchée après deux positions espacées d'au moins 30 minutes, distantes de 25 mètres au plus et indiquant toutes deux une vitesse de 5 km/h ou moins. Une alerte active est résolue automatiquement lorsque la condition cesse.

## Simulateur et rétention

Pour les tests, un utilisateur `AGENCE` ou `ADMIN` peut générer un point synthétique (Casablanca si aucune position n'existe) :

```http
POST /api/iot/simulate
Authorization: Bearer <JWT>
Content-Type: application/json

{ "vehicleId": 17 }
```

Les positions antérieures à six mois sont supprimées quotidiennement à 03:30. L'horaire est configurable avec `IOT_RETENTION_CRON`; la limite de vitesse avec `IOT_SPEED_LIMIT_KMH`.
