# AffiliatLink

Backend Java 17 / Spring Boot, PostgreSQL, Flyway, MapStruct et Spring Modulith.

## Module affiliate — US1 à US8

Participation avec identité JWT, redirection publique avec déduplication et IP hachée,
postback idempotent, commissions CPC/CPL/CPA avec budget protégé contre la concurrence,
validation/refus, performances paginées, quota par advertiser et événements durables.
Les migrations nouvelles commencent à V9 ; V1–V8 restent inchangées.

- [Endpoints, corps JSON et accès](docs/affiliate/endpoints.md)
- [Diagrammes de classes, modules et séquences](docs/affiliate/diagrams.md)
- [Guide pédagogique pour le débriefing](docs/affiliate/guide-pedagogique.md)
- [Analyse préalable et décisions autorisées](docs/affiliate/integration-plan.md)
- [Provenance et adaptations de la référence autorisée](docs/affiliate/adaptations.md)
- [Résultats réels des validations](docs/affiliate/validation.md)
- [Matrice des critères d’acceptation et des tests](docs/affiliate/acceptance-matrix.md)
- [Démarrage et scénario de démonstration](docs/affiliate/demo.md)
- [Collection Postman des huit US](docs/affiliate/affiliate.postman_collection.json)
- [Lanceur Postman sur PostgreSQL jetable](scripts/affiliate-postman-demo.cjs)
- [Rapport final, résultats chiffrés et PR](docs/affiliate/final-report.md)
- [Adaptation PENDING sur la branche US1](docs/affiliate/us1-pending-security.md)

Un publisher PENDING peut se connecter pour atteindre uniquement la participation,
qui lui répond 409 ; son JWT ne donne aucun accès aux autres routes ni au refresh.
Après activation, les permissions normales s’appliquent. SUSPENDED reste bloqué.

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
$ipBytes = New-Object byte[] 32
$rng.GetBytes($ipBytes)
$env:AFFILIATE_IP_HASH_SECRET_BASE64 = [Convert]::ToBase64String($ipBytes)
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
Un changement de clé invalide les anciens access tokens. `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` et les
variables SMTP permettent d'adapter la configuration locale sans versionner de secrets.

`AFFILIATE_IP_HASH_SECRET_BASE64` est une clé HMAC distincte, obligatoire, Base64 d’au
moins 32 octets. Fournir une clé stable hors du dépôt pour conserver la déduplication
des IP après redémarrage. `AFFILIATE_PUBLIC_BASE_URL` vaut par défaut
`http://localhost:8081`. `AFFILIATE_POSTBACK_MAX_PER_MINUTE` vaut 60 ; utiliser 5 pour
la démonstration du quota. Ces variables se configurent avant de démarrer le serveur.

## Tests

Java 17 et Docker sont nécessaires. Depuis la racine du dépôt :

```powershell
mvn clean verify
# Ou utiliser le wrapper : .\mvnw.cmd clean verify
# Démonstration ordonnée avec HTTP réel et PostgreSQL isolé :
mvn '-Dit.test=SecurityDemoIT,CampaignCreationOwnershipIT' verify
```

Les tests génèrent leur propre clé et leurs mots de passe en mémoire. Testcontainers
fournit PostgreSQL sur des ports temporaires ; les scénarios HTTP démarrent Spring Boot
sur un port aléatoire. Les résultats sont dans `target/surefire-reports` et
`target/failsafe-reports`, la couverture dans `target/site/jacoco`.

## Sécurité et livraison du Brief 5

La [documentation de sécurité](docs/security.md) décrit le modèle réellement utilisé,
la matrice des routes, les diagrammes éditables, le contrat de création des offres et
le parcours login/refresh/logout. La [matrice de conformité au brief officiel](docs/brief5-compliance.md)
associe chaque exigence au code, aux tests nommés et aux PR. Le [plan de démonstration](docs/demo.md)
prépare les séquences chronométrées. La [revue Jira](docs/brief5-jira-review.md) propose des
corrections sans changer les tickets existants.

Les mots de passe utilisent PBKDF2. L'access JWT HS256 dure 15 minutes ; le refresh est
une preuve opaque associée à `RefreshSession`, conservée sous forme d'empreinte et
renouvelée par rotation. Pour les routes métier, envoyer seulement l'access dans
`Authorization: Bearer …`. Login, refresh et logout s'utilisent sans cet en-tête ; le
refresh se transmet dans le JSON `refreshToken`.

Un `PUT /api/offres/{id}` autorise seulement l'ADVERTISER propriétaire. À la création,
l'identifiant du profil authentifié impose le propriétaire, même si le client fournit
un autre `advertiserId`. Les refus d'authentification donnent 401, ceux d'autorisation 403.

Le [Brief 5 officiel communiqué le 6 décembre 2026](docs/brief5-official.md) est la référence.
La création d'une campagne donne 201 pour le propriétaire de l'offre et 403 pour un autre
advertiser, sans insertion. Pour le brief affiliate, le PATCH du statut campagne a été
explicitement autorisé à l’advertiser actif propriétaire ; les transitions existantes
restent vérifiées côté service. Le renouvellement via l'API est testé,
et le [déclenchement automatique côté client est documenté](docs/client-refresh.md),
conformément au périmètre API seul confirmé par l'utilisateur. Si une interface est exigée
pour l'évaluation, ce point reste à confirmer avec le formateur. La validation orale reste humaine.

### Sources et décisions de sécurité

| Choix local | Justification et documentation consultée |
|---|---|
| PBKDF2 via PasswordEncoder | Hachage adaptatif salé, comparaison par l'encodeur ; [stockage des mots de passe](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html). |
| JWT HS256, clé externe, durée de 15 minutes | Émission et validation partagent les paramètres ; [resource server JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html), [configuration externe](https://docs.spring.io/spring-boot/reference/features/external-config.html). La durée est notre choix, pas une valeur imposée par ces documents. |
| Refresh opaque aléatoire, empreinte SHA-256, rotation | La preuve n'a pas besoin de porter des claims ; [RFC 6749 §1.5](https://www.rfc-editor.org/rfc/rfc6749#section-1.5). Ce backend n'est pas présenté comme un serveur OAuth complet ni comme une implémentation de toutes les politiques RFC 9700. |
| Rotation transactionnelle sous verrou | Empêche deux consommations concurrentes ; [verrouillage JPA](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html), [rollback](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html). |
| Rôles dans la chaîne, propriété dans les services | Refus avant MVC pour le rôle ; contrôle profileId/propriétaire avant mutation ; [autorisation HTTP](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html), [architecture des filtres](https://docs.spring.io/spring-security/reference/servlet/architecture.html). |
| Frontières par contrats publics | Identifiants et CurrentActor évitent les imports d'entités internes ; [vérification Modulith](https://docs.spring.io/spring-modulith/reference/verification.html). |
| Confidentialité des diagnostics | DTO masqués, erreurs SQL détaillées désactivées ; [journalisation Spring Boot](https://docs.spring.io/spring-boot/reference/features/logging.html). |

Les références en ligne peuvent décrire une version plus récente. La chaîne documentée
est extraite de l'application testée (Spring Boot 4.1.1, Spring Security 7.1.1), sans
déduire sa liste de filtres d'un exemple de documentation.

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

| Méthode | URL | Résultat nominal | Accès |
|---|---|---|---|
| POST | `/api/auth/login` | 200 | Public ; compte actif et credentials valides |
| POST | `/api/auth/refresh` | 200 | Public ; preuve refresh valide dans le JSON |
| POST | `/api/auth/logout` | 204 | Public ; preuve refresh connue dans le JSON |
| POST | `/api/publishers` | 201 | Public, inscription |
| GET | `/api/publishers` ou `/api/publishers/{id}` | 200 | ADMIN |
| POST | `/api/advertisers` | 201 | Public, inscription |
| GET | `/api/advertisers` ou `/api/advertisers/{id}` | 200 | ADMIN |
| PATCH | `/api/admin/profiles/{id}/status` | 204 | ADMIN |
| POST | `/api/offres` | 201 | ADVERTISER, propriétaire imposé |
| PUT | `/api/offres/{id}` | 200 | ADVERTISER propriétaire |
| GET | `/api/offres/{id}` avec campagnes | 200 | Les trois rôles authentifiés |
| GET | `/api/offres?niche=TECH&advertiserId=1&tag=java&keyword=formation&page=0&size=10&sort=title,asc` | 200 | Les trois rôles authentifiés |
| POST | `/api/offres/{id}/campaigns` | 201 | ADVERTISER propriétaire de l'offre |
| GET | `/api/campaigns?status=ACTIVE` | 200 | ADMIN |
| PATCH | `/api/campaigns/{id}/status` | 403 avec identité valide | Refus par défaut ; permission à confirmer |

Les PATCH attendent un objet JSON tel que `{"status":"ACTIVE"}`.
Le DTO Java correspondant aux campagnes est `UpdateCampaignStatusRequest`.
Le tri accepte `id`, `title`, `niche`, `advertiserId`, `createdAt`, avec `asc` ou `desc`.
La taille des pages va de 1 à 200. Les erreurs utilisent ProblemDetail : 400 pour une entrée
invalide, 404 pour une ressource absente et 409 pour une règle métier ou un conflit de données.

### Comprendre les erreurs

Les erreurs gérées utilisent `application/problem+json` avec `status`, `title` et `detail`.
Les erreurs métier/validation ajoutent `instance` et un `code` ; les réponses 401/403
produites directement par les filtres restent génériques et n'ajoutent pas ces deux champs.
La validation renvoie toutes les erreurs de champs dans `errors`, sans recopier leurs valeurs :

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
| 401 | Refus d'authentification | Fournir un access valide ; renouveler seulement si la preuve refresh reste valide |
| 403 | Refus d'autorisation | Vérifier le rôle ou le propriétaire ; refresh ne donne pas de droits supplémentaires |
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
Le modèle interne des campagnes autorise DRAFT → ACTIVE, ACTIVE → PAUSED/ENDED,
PAUSED → ACTIVE/ENDED ; ENDED est terminal. L'écriture HTTP de leur statut reste refusée
jusqu'à confirmation des permissions.
Une campagne expirée ne peut pas être activée. L'activation vérifie l'annonceur et verrouille
l'offre : pause de l'ancienne campagne et activation de la nouvelle dans une seule transaction.

CPC, CPL et CPA_FIXED exigent un montant > 0 ; CPA_PERCENT accepte 0 à 100 inclus.
Les tags sont normalisés en minuscules ; ON CONFLICT évite les doublons lors d'insertions simultanées.

## Production Ready : configuration, profils et logs

Le même JAR utilise `SPRING_PROFILES_ACTIVE=dev`, `test` ou `prod`.
Les secrets sont fournis par l'environnement : `DB_PASSWORD`, `AUTH_JWT_SECRET`
et `AFFILIATE_IP_HASH_SECRET_BASE64` (deux secrets indépendants de 32 octets en Base64).
En production, fournir aussi `DB_URL`, `DB_USERNAME`, `SMTP_HOST`, `SMTP_USERNAME`,
`SMTP_PASSWORD` et `AFFILIATE_PUBLIC_BASE_URL`. Ne pas versionner de fichier `.env`.

Les règles validées au démarrage sont `AFFILIATE_ATTRIBUTION_WINDOW` (défaut `30d`),
`AFFILIATE_DEDUP_WINDOW` (`10m`) et `AFFILIATE_POSTBACK_MAX_PER_MINUTE` (`60`).
Les durées et le quota doivent être strictement positifs. Une modification demande
un redémarrage, sans recompilation. Le profil test désactive Docker Compose.

SLF4J/Logback émet du JSON sur la console et dans `logs/affiliatlink.log` : clics,
postbacks acceptés/doublons/refusés avec raison contrôlée, commissions, décisions,
pauses automatiques. Les corps HTTP, emails, IP, commandes et secrets ne sont pas loggés.
Les logs et les résultats bruts de démonstration restent ignorés par Git.

Pour démarrer uniquement l'observabilité locale sans toucher à PostgreSQL :
`docker compose up -d --no-deps lgtm` (fournir `DB_PASSWORD` dans l'environnement
pour permettre la lecture du compose). Grafana : http://localhost:3000.

Validation isolée : `mvn verify`, puis `node scripts/affiliate-postman-demo.cjs`.
Le script exige un JAR construit et le CLI Postman ; il crée ses propres services
temporaires et secrets. Voir [le suivi Production Ready](docs/production-ready/checklist.md).

### Actuator et métriques métier (US2)

Seuls les GET `/actuator/health`, `/actuator/health/liveness` et
`/actuator/health/readiness` sont publics, sans détails techniques. La readiness
inclut PostgreSQL ; la liveness reste indépendante de la base. `/actuator/info`
et `/actuator/metrics` demandent un JWT ADMIN valide. Les endpoints env, beans,
loggers, heapdump et shutdown ne sont pas exposés. `/info` fournit les métadonnées
app et build ; `APP_CONTACT` et `APP_DEVELOPER` permettent de les personnaliser.

Les compteurs de clics, commissions, décisions et pauses automatiques sont mis
à jour après commit. Les postbacks ont un Timer par tentative HTTP, y compris
doublons et refus ; le compteur de limites mesure les HTTP 429. Les tags restent
dans les listes du brief et les CPA_FIXED/CPA_PERCENT sont regroupés sous `CPA`.
Les requêtes HTTP, JVM et connexions utilisent les métriques automatiques Boot.

### OTLP et Grafana (US3)

Spring Boot 4.1.2 utilise le starter OpenTelemetry, Micrometer Observation et
l'appender Logback OpenTelemetry. Le span `affiliate.postback.process` porte le
résultat et une raison contrôlée, sous la trace HTTP. Les logs de la requête
contiennent `traceId` et `spanId`. Le contexte des listeners asynchrones est propagé.
Les messages d'exception privés ne sont pas enregistrés dans le span métier.

Le profil `dev` active l'export local et échantillonne toutes les traces. L'export
est désactivé dans `test` ; dans la configuration commune et `prod`, il faut
`TELEMETRY_ENABLED=true`. `OTEL_EXPORTER_OTLP_ENDPOINT` désigne la base HTTP OTLP
(défaut `http://localhost:4318`, sans `/v1/...`), `OTEL_SERVICE_NAME` vaut
`affiliatlink`, `TRACING_SAMPLING_PROBABILITY` vaut 0.1 hors dev et
`METRICS_EXPORT_STEP` vaut 30s hors dev. Les métriques sont cumulatives, en secondes.
En production, fournir explicitement l'endpoint de l'infrastructure retenue.
Un arrêt de LGTM n'annule pas les transactions métier ; les files d'export sont bornées.

Le dashboard **AffiliatLink — Activité métier** est provisionné par Compose depuis
`observability/grafana/`. Il couvre clics, postbacks et durée, limites, commissions,
décisions et pauses. Les compteurs repartent de zéro au redémarrage du processus.
Grafana : http://localhost:3000/d/affiliatlink-business. Dans Explore/Tempo, ouvrir
un span postback puis ses logs Loki ; le lien inverse est également configuré par LGTM.

Démonstration complète avec PostgreSQL/SMTP jetables et secrets générés :

```powershell
docker compose up -d --no-deps lgtm
mvn -Pcli-build clean verify
$env:TELEMETRY_ENABLED='true'
$env:SPRING_PROFILES_ACTIVE='dev'
$env:TRACING_SAMPLING_PROBABILITY='1.0'
$env:METRICS_EXPORT_STEP='5s'
node scripts/affiliate-postman-demo.cjs
node scripts/validate-telemetry.cjs
```

Le profil Maven `cli-build` isole les artefacts dans `target/cli` pour éviter les
écritures concurrentes de l'IDE dans `target/classes`. Ce n'est pas une copie du projet.
La démo préfère son JAR ; `AFFILIATE_JAR` permet d'en choisir un autre. Le rapport
Postman vérifie aussi le JSON, les événements métier, la confidentialité et la
corrélation de tous les logs postback. Le validateur interroge réellement les
sources Prometheus/Tempo/Loki et chaque requête du dashboard. Rapports bruts :
`logs/` ; seules les synthèses sans secrets sont versionnées.

Références : [Spring Boot — OpenTelemetry](https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/)
et [configuration Logback/OTLP](https://docs.spring.io/spring-boot/4.1/reference/actuator/loggers.html).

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
