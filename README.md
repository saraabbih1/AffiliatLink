# AffiliatLink

Backend Java 17 / Spring Boot, PostgreSQL, Flyway, MapStruct et Spring Modulith.

## Démarrage local

Prérequis : Java 17 et Docker Desktop démarré.

```powershell
# Mot de passe du PostgreSQL existant, saisi sans affichage.
$dbSecret = Read-Host 'DB_PASSWORD' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $dbSecret).Password
# Clé de développement pour cette exécution, conservée uniquement en mémoire.
$jwtBytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($jwtBytes)
$env:AUTH_JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
$rng.Dispose()
.\mvnw.cmd spring-boot:run
```

Spring Boot démarre PostgreSQL et Mailpit via Docker Compose. API : `http://localhost:8081`.
Les emails de développement sont capturés dans Mailpit : `http://localhost:8025`, SMTP sur
`localhost:1025`. Ils ne sont pas envoyés sur Internet.

Pour lancer le JAR, démarrer d'abord les services avec `docker compose up -d`.

`AUTH_JWT_SECRET` est obligatoire : une clé Base64 d'au moins 32 octets après décodage.
En environnement partagé, fournir une clé stable par configuration externe. `DB_PASSWORD`
est obligatoire pour le démarrage local et Compose et doit correspondre au volume
PostgreSQL existant ; fournir une variable ne change pas le mot de passe de cette base.
Les tests génèrent leur propre mot de passe PostgreSQL, sans demander cette saisie.
Un changement
de clé invalide les anciens access tokens. `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` et les
variables SMTP permettent d'adapter la configuration locale sans versionner de secrets.

## Tests

Java 17 et Docker sont nécessaires. Depuis la racine du dépôt :

```powershell
mvn clean verify
# Ou utiliser le wrapper : .\mvnw.cmd clean verify
# Démonstration ciblée avec HTTP réel et PostgreSQL isolé :
mvn '-Dit.test=AuthenticationRegressionIT,SecurityIT,LogoutIT,OfferOwnershipIT' verify
```

Les tests génèrent leur propre clé et leurs mots de passe en mémoire. Testcontainers
fournit PostgreSQL sur des ports temporaires ; les scénarios HTTP démarrent Spring Boot
sur un port aléatoire. Les résultats sont dans `target/surefire-reports` et
`target/failsafe-reports`, la couverture dans `target/site/jacoco`.

## Sécurité et livraison du Brief 5

La [documentation de sécurité](docs/security.md) décrit le modèle réellement utilisé,
la matrice des routes, les diagrammes éditables, le contrat de création des offres et
le parcours login/refresh/logout. Le [bilan de validation et la démo](docs/brief5-validation.md)
associent les scénarios exécutés aux tests et aux PR intégrées.

Les mots de passe utilisent PBKDF2. L'access JWT HS256 dure 15 minutes ; le refresh est
une preuve opaque associée à `RefreshSession`, conservée sous forme d'empreinte et
renouvelée par rotation. Pour les routes métier, envoyer seulement l'access dans
`Authorization: Bearer …`. Login, refresh et logout s'utilisent sans cet en-tête ; le
refresh se transmet dans le JSON `refreshToken`.

Un `PUT /api/offres/{id}` autorise seulement l'ADVERTISER propriétaire. À la création,
l'identifiant du profil authentifié impose le propriétaire, même si le client fournit
un autre `advertiserId`. Les refus d'authentification donnent 401, ceux d'autorisation 403.

Le Brief 5 officiel n'a pas encore été retrouvé. Les critères dépendant de sa matrice
complète restent à confirmer ; les tickets d'un autre dépôt ne remplacent pas ce brief.

## Architecture

- `common` est un module ouvert sans dépendance vers les modules métier.
- `auth` porte les comptes, les sessions, les tokens et la configuration Spring Security.
- `profile` dépend de `common` et de l'API publique `auth` pour créer les comptes ;
  il implémente `LoginProfileStatus` pour exposer l'état courant des profils.
- `CurrentActor`, dans `common`, transmet une identité fiable aux services métier ;
  son implémentation Spring Security est dans `auth`.
- `offer` dépend de `profile` et `common`, via `ProfileApi` et l'événement `ProfileSuspended`.
- Les `package-info.java` déclarent les dépendances autorisées. Les types publics à la racine
  sont les API ; les sous-packages sont internes.
- `OfferApi.getCampaign(id)` retourne `Optional<CampaignView>`, sans exposer d'entité JPA.

## API

| Méthode | URL | Succès |
|---|---|---|
| POST | `/api/publishers` | 201 |
| GET | `/api/publishers` ou `/api/publishers/{id}` | 200 |
| POST | `/api/advertisers` | 201 |
| GET | `/api/advertisers` ou `/api/advertisers/{id}` | 200 |
| PATCH | `/api/admin/profiles/{id}/status` | 204 |
| POST | `/api/offres` | 201 |
| PUT | `/api/offres/{id}` | 200 |
| GET | `/api/offres/{id}` avec campagnes | 200 |
| GET | `/api/offres?niche=TECH&advertiserId=1&tag=java&keyword=formation&page=0&size=10&sort=title,asc` | 200 |
| POST | `/api/offres/{id}/campaigns` | 201 |
| GET | `/api/campaigns?status=ACTIVE` | 200 |
| PATCH | `/api/campaigns/{id}/status` | 204 |

Les PATCH attendent un objet JSON tel que `{"status":"ACTIVE"}`.
Le DTO Java correspondant aux campagnes est `UpdateCampaignStatusRequest`.
Le tri accepte `id`, `title`, `niche`, `advertiserId`, `createdAt`, avec `asc` ou `desc`.
La taille des pages va de 1 à 200. Les erreurs utilisent ProblemDetail : 400 pour une entrée
invalide, 404 pour une ressource absente et 409 pour une règle métier ou un conflit de données.

### Comprendre les erreurs

Toutes les erreurs gérées par l'API utilisent `application/problem+json` avec `status`, `title`,
`detail`, `instance` (le chemin demandé) et un `code` stable. La validation renvoie toutes les
erreurs de champs dans `errors`, sans recopier leurs valeurs :

```json
{
  "type": "urn:affiliatlink:error:validation-error",
  "title": "Bad Request",
  "status": 400,
  "detail": "Correct the fields listed in errors and try again.",
  "instance": "/api/offres",
  "code": "VALIDATION_ERROR",
  "errors": [{"field": "title", "message": "must not be blank"}]
}
```

| Statut | Code courant | Action |
|---|---|---|
| 400 | VALIDATION_ERROR | Corriger les champs de `errors` |
| 400 | INVALID_JSON | Vérifier le JSON, les types, dates et enums |
| 404 | RESOURCE_NOT_FOUND | Vérifier l'URL ou l'identifiant |
| 405 | METHOD_NOT_ALLOWED | Utiliser une méthode du header `Allow` |
| 409 | EMAIL_ALREADY_EXISTS | Utiliser un email qui n'est pas déjà enregistré |
| 409 | INVALID_STATUS_TRANSITION / BUSINESS_RULE_VIOLATION | Vérifier l'état actuel du compte ou de la campagne |
| 409 | CONCURRENT_UPDATE | Actualiser la ressource puis réessayer |
| 409 | REFERENCE_CONFLICT / DATA_CONFLICT / DUPLICATE_RESOURCE | Vérifier les données et les références |
| 415 | UNSUPPORTED_MEDIA_TYPE | Envoyer `Content-Type: application/json` |
| 500 | INTERNAL_ERROR | Réessayer ou communiquer `errorId` au développeur |
| 503 | DATABASE_UNAVAILABLE | Réessayer lorsque la base est disponible |

Les erreurs internes ne sont pas présentées comme des erreurs de saisie. Leur réponse masque
les détails techniques et fournit un `errorId` également présent dans les logs.

Comptes : PENDING → ACTIVE, ACTIVE → SUSPENDED, SUSPENDED → ACTIVE. Aucune suppression.
Campagnes : DRAFT → ACTIVE, ACTIVE → PAUSED/ENDED, PAUSED → ACTIVE/ENDED. ENDED est terminal.
Une campagne expirée ne peut pas être activée. L'activation vérifie l'annonceur et verrouille
l'offre : pause de l'ancienne campagne et activation de la nouvelle dans une seule transaction.

CPC, CPL et CPA_FIXED exigent un montant > 0 ; CPA_PERCENT accepte 0 à 100 inclus.
Les tags sont normalisés en minuscules ; ON CONFLICT évite les doublons lors d'insertions simultanées.

## Base de données

Flyway gère le schéma ; Hibernate reste en `ddl-auto: validate`.
V6 renomme les tables sans recréer ni supprimer les données :

| Avant V6 | Après V6 |
|---|---|
| offers | offer_offers |
| campaigns | offer_campaigns |
| tags | offer_tags |
| offer_tags (jointure) | offer_offer_tags |

Les tables profile_profiles, profile_publishers et profile_advertisers sont conservées.
event_publication et flyway_schema_history sont techniques. Les migrations déjà appliquées
ne doivent pas être modifiées ; ajouter une nouvelle version.

## Suspension et notifications

1. `profile` enregistre la suspension et publie `ProfileSuspended`.
2. Après le commit, un `ApplicationModuleListener` met les campagnes actives en PAUSED dans
   sa propre transaction, puis publie `AdvertiserCampaignsPaused` si des campagnes ont été arrêtées.
3. Après ce second commit, un listener envoie un email individuel à chaque publisher ACTIVE,
   selon le choix retenu pour cette phase sans module affiliate.

Les publications sont persistées par Modulith. Un échec SMTP laisse une publication incomplète,
rejouée au redémarrage. La livraison est de type au moins une fois : une reprise après un échec
partiel peut renvoyer un email déjà reçu. L'échec SMTP n'annule pas la suspension ni la pause.

SMTP externe : configurer `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
`SMTP_AUTH`, `SMTP_STARTTLS` et `NOTIFICATIONS_FROM` dans l'environnement.
Les logs applicatifs utilisent des identifiants et des compteurs, pas les emails ni le contenu
des requêtes. Les traces SQL sont désactivées par défaut.

## Vérification de l'architecture

```powershell
.\mvnw.cmd '-Dtest=ModularityTest' test
```
