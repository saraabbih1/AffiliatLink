# AffiliatLink

Backend Java 17 / Spring Boot, PostgreSQL, Flyway, MapStruct et Spring Modulith.

## Démarrage local

Prérequis : Java 17 et Docker Desktop démarré.

```powershell
.\mvnw.cmd spring-boot:run
```

Spring Boot démarre PostgreSQL et Mailpit via Docker Compose. API : `http://localhost:8081`.
Les emails de développement sont capturés dans Mailpit : `http://localhost:8025`, SMTP sur
`localhost:1025`. Ils ne sont pas envoyés sur Internet.

Pour lancer le JAR, démarrer d'abord les services avec `docker compose up -d`.

## Architecture

- `common` est un module ouvert sans dépendance vers les modules métier.
- `profile` dépend uniquement de `common`.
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

## Brief 4 — tests et couverture

Validation du 2 décembre 2026 : **214 tests réussis**, aucun échec ni test ignoré,
**88,23 %** de couverture des lignes JaCoCo. SonarQube : **0 bug, 0 vulnérabilité**
et **Quality Gate validé**. Le détail des mesures et de la traçabilité est dans le rapport.

Exécuter les cinq niveaux de tests (Docker Desktop doit être démarré) :

```powershell
.\mvnw.cmd clean verify
# Ou, si Maven est installé :
mvn clean verify
```

Surefire exécute les `*Test` sans contexte Spring. Failsafe exécute les `*IT`,
y compris `@WebMvcTest`, les repositories `@DataJpaTest`, les tests Modulith et les
parcours `@SpringBootTest`. Les bases de tests sont des conteneurs PostgreSQL 17
éphémères ; Docker Compose est désactivé dans les tests. La base locale n'est pas utilisée.
Les tests repository sont annulés après chaque méthode ; les parcours HTTP utilisent
des annonceurs distincts. Les événements asynchrones sont attendus avec Scenario/Awaitility
et un délai maximal de 15 secondes.

Les JVM de tests sont limitées à 768 Mio. JaCoCo cumule les exécutions Surefire et
Failsafe dans `target/jacoco.exec`. `verify` produit automatiquement :

- `target/site/jacoco/index.html` : rapport lisible dans le navigateur ;
- `target/site/jacoco/jacoco.xml` : rapport importé par SonarQube ;
- `target/surefire-reports` et `target/failsafe-reports` : résultats JUnit détaillés.

Le build échoue si la couverture des lignes est inférieure à **60 %**. Seuls la classe
principale, les packages de configuration et les DTO sont exclus de la mesure ; les
services, entités, listeners, specifications et mappers générés restent mesurés.
Le projet n'utilise pas Lombok. Les résultats mesurés et la traçabilité figurent dans
[BRIEF4_REPORT.md](BRIEF4_REPORT.md).

## SonarQube local

Le profil Compose `quality` ajoute SonarQube sur **http://localhost:9001** et un
PostgreSQL dédié, sans exposer son port et sans toucher au volume `postgres_data`.
L'image SonarQube est figée par son digest pour reproduire la version analysée.

```powershell
docker compose --profile quality up -d sonarqube
Invoke-RestMethod http://localhost:9001/api/system/status
```

Attendre `UP`. Sur une instance neuve, se connecter avec le compte initial fourni par
SonarQube (`admin` / `admin`), changer son mot de passe puis créer un token d'analyse
du projet `affiliatlink` depuis **My Account > Security**. Les identifiants de la
base Sonar locale peuvent être personnalisés avec `SONAR_DB_PASSWORD` avant son premier démarrage.

Après un `clean verify` réussi :

```powershell
$env:SONAR_HOST_URL = 'http://localhost:9001'
$sonarSecret = Read-Host 'Token SonarQube' -AsSecureString
$env:SONAR_TOKEN = [System.Net.NetworkCredential]::new('', $sonarSecret).Password
.\mvnw.cmd sonar:sonar '-Dsonar.qualitygate.wait=true'
Remove-Item Env:SONAR_TOKEN
```

Le token est transmis par variable d'environnement, jamais dans le POM ou dans Git.
La configuration Maven importe le XML JaCoCo et les rapports des deux moteurs de tests.
Les exclusions de couverture ne retirent aucun fichier de l'analyse des bugs ou vulnérabilités.

Pour recalculer les totaux JUnit et la couverture à partir des rapports produits :

```powershell
.\scripts\Measure-Brief4.ps1
```

Pour arrêter uniquement les outils qualité en conservant leurs données :

```powershell
docker compose --profile quality stop sonarqube sonar-db
```

Ne pas utiliser `down -v` : cela supprimerait les volumes. L'ancien conteneur éventuel
nommé `sonarqube` est indépendant de `affiliatlink-sonarqube-1`.

Documentation officielle : [scanner Maven](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/scanners/sonarscanner-for-maven)
et [import JaCoCo](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/test-coverage/java-test-coverage).
