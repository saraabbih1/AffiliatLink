# Sécurité réellement appliquée

Cette documentation décrit `saraabbih1/AffiliatLink`. Le modèle local `AuthAccount` /
`RefreshSession` est conservé. Le [brief officiel](brief5-official.md), communiqué le
6 décembre 2026, est la référence ; les tickets d'un autre dépôt constituent uniquement
du contexte et ne définissent ni les entités ni les durées ici.

## Configuration et contrats d'authentification

`AUTH_JWT_SECRET` fournit une clé Base64 d'au moins 32 octets. `AccessTokenService` et
`JwtConfig` utilisent la même configuration externe et HS256. Aucun bearer n'est conservé
dans les sources, les exemples ou les résultats de tests versionnés.

| Route publique | JSON attendu | Résultat nominal |
|---|---|---|
| POST `/api/publishers` | email, password (8 caractères minimum), firstName, lastName, niche, country ; bio facultatif | 201, profil PENDING, rôle PUBLISHER |
| POST `/api/advertisers` | email, password (8 caractères minimum), companyName, sector ; website facultatif | 201, profil PENDING, rôle ADVERTISER |
| POST `/api/auth/login` | email, password | 200, accessToken et refreshToken, Cache-Control: no-store |
| POST `/api/auth/refresh` | refreshToken | 200, nouvelle paire, Cache-Control: no-store |
| POST `/api/auth/logout` | refreshToken | 204, révocation de la session prouvée |

Le rôle d'inscription provient de la route. Le profil et le compte sont créés dans la
même transaction. Une entrée invalide donne 400, un email déjà utilisé 409. Les réponses
d'inscription n'exposent ni mot de passe ni hash et ne fournissent pas de token.

Le login exige un compte enabled et un profil ACTIVE ; ADMIN enabled peut n'avoir aucun
profil commercial. Exception US1 explicitement autorisée : un publisher PENDING peut
obtenir le même JWT/session, mais celui-ci n’est accepté que pour POST participation,
qui renvoie 409 via la règle métier. Les autres routes et le refresh restent refusés
tant que le profil est PENDING. Un advertiser PENDING, tout profil SUSPENDED, un compte
désactivé ou de mauvais identifiants gardent le refus générique 401.
`PasswordConfig` utilise PBKDF2, avec les paramètres Spring
Security v5.8 fournis par `Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()`.

Dans Postman, choisir No Auth sur login/refresh/logout et envoyer la preuve refresh dans
le JSON. Un Bearer invalide peut être refusé par le filtre avant une route publique.

## Modèle et cycle de vie

Diagramme éditable Mermaid, avec les attributs utiles à la sécurité :

```mermaid
classDiagram
    class AuthAccount {
        Long id
        String loginEmail
        String passwordHash
        Role role
        Long profileId
        boolean enabled
    }
    class RefreshSession {
        Long id
        Long accountId
        String tokenHash
        Instant expiresAt
        Instant revokedAt
    }
    class Profile {
        Long id
        String email
        ProfileStatus status
    }
    class Publisher
    class Advertiser
    class Offer {
        Long id
        Long advertiserId
        String title
    }
    class Campaign {
        Long id
        CampaignStatus status
    }
    class CurrentActor {
        <<interface>>
        requireAdvertiserProfileId() Long
        requireOwnership(Long advertiserId)
    }
    class SecurityCurrentActor
    class OfferService
    class CampaignService
    AuthAccount "1" --> "0..*" RefreshSession : accountId
    AuthAccount ..> Profile : profileId
    Profile <|-- Publisher
    Profile <|-- Advertiser
    Offer ..> Advertiser : advertiserId
    Offer "1" <-- "0..*" Campaign : offer
    CurrentActor <|.. SecurityCurrentActor
    OfferService ..> CurrentActor
    CampaignService ..> CurrentActor : création uniquement
```

Les liens entre modules reposent sur des identifiants et des contrats publics. `profile`
utilise `AuthAccountService` et implémente `LoginProfileStatus` ; les services d'offre
utilisent `CurrentActor` dans `common`, sans importer les entités internes `auth`.
Le JWT d'accès n'est pas une entité persistée. Le modèle ne comporte pas de `AuthSession`
UUID, de table distincte de refresh JWT ni de limite d'inactivité ajoutée depuis un autre projet.

L'access dure 900 secondes. Il contient `iss=affiliatlink`, une audience incluant
`affiliatlink-api`, `token_use=access`, `sub` (identifiant du compte), `role`, `sid`
(identifiant de RefreshSession), `iat`, `exp` et éventuellement `profileId`.
Le décodeur vérifie signature, algorithme, issuer, audience, usage, présence/validité
de l'expiration, puis session, compte, profil et cohérence des claims. La validation
temporelle conserve la tolérance par défaut de Spring Security.

Le refresh est une valeur opaque de 32 octets aléatoires encodés en Base64URL, pas un JWT.
Seule son empreinte SHA-256 est stockée. La session expire après 7 jours. La rotation
verrouille la ligne, la révoque et crée une nouvelle RefreshSession avec sa nouvelle preuve,
dans la même transaction. Le nouvel access référence cette nouvelle ligne. L'ancien
access et l'ancien refresh sont refusés ; un rejeu ne révoque pas la nouvelle ligne.
Chaque rotation démarre actuellement une nouvelle période de 7 jours.

Le serveur fournit l'opération de renouvellement. Aucun client de production dans ce
dépôt ne la déclenche automatiquement pendant l'utilisation. Le périmètre API seul est
confirmé par l'utilisateur ; [l'intégration automatique côté client](client-refresh.md)
est documentée. Un client remplacera la paire en mémoire et sérialisera ses demandes de
refresh ; les tests de concurrence vérifient le refus d'une seconde consommation. Une
démonstration dans une interface reste à confirmer avec le formateur si elle est exigée.

Le logout d'une preuve connue est idempotent (204), y compris après révocation. Une preuve
inconnue ou mal formée donne 401, une preuve vide 400. La session concernée perd ses accès ;
les autres connexions du compte restent utilisables. Le compte et le profil sont relus à
chaque accès : un profil inactif ou un compte désactivé donne 401. Leur changement d'état
ne remplace pas ici la révocation persistée de toutes les sessions.

## Chaîne de sécurité et refus

La chaîne ci-dessous est celle de `FilterChainProxy`, dans son ordre d'exécution, sur
Spring Security 7.1.1. `SecurityDemoIT` l'extrait de l'application avec serveur réel dans
`target/security-runtime-filter-chain.txt` ; `SecurityFilterChainTest` produit aussi une
capture de sa tranche MVC dans `target/security-filter-chain.txt`. Les filtres Servlet
généraux du conteneur ne font pas partie de cette liste Spring Security.

```mermaid
flowchart TD
    A[DisableEncodeUrlFilter] --> B[WebAsyncManagerIntegrationFilter]
    B --> C[SecurityContextHolderFilter]
    C --> D[HeaderWriterFilter]
    D --> E[OAuth2ProtectedResourceMetadataFilter]
    E --> F[BearerTokenAuthenticationFilter : JWT]
    F --> G[SecurityContextHolderAwareRequestFilter]
    G --> H[AnonymousAuthenticationFilter]
    H --> I[SessionManagementFilter]
    I --> J[ExceptionTranslationFilter]
    J --> K[AuthorizationFilter]
    K --> L[DispatcherServlet puis contrôleur]
```

Le parcours détaillé d'authentification et de contrôle métier est :

```mermaid
flowchart TD
    Client --> DelegatingFilterProxy --> FilterChainProxy --> BearerTokenAuthenticationFilter
    BearerTokenAuthenticationFilter --> JwtAuthenticationProvider --> NimbusJwtDecoder
    NimbusJwtDecoder --> Signature[Signature HS256 et claims]
    Signature -->|valides| JwtSessionValidator
    Signature -->|invalides| Unauthorized[AuthenticationEntryPoint : 401]
    JwtSessionValidator -->|état ou identité invalide| Unauthorized
    JwtSessionValidator -->|valide| JwtAuthenticationConverter
    JwtAuthenticationConverter --> SecurityContext --> AuthorizationFilter
    AuthorizationFilter -->|rôle insuffisant| Forbidden[AccessDeniedHandler : 403]
    AuthorizationFilter -->|autorisé| DispatcherServlet --> Controller --> OfferService
    OfferService --> CurrentActor
    CurrentActor -->|autre propriétaire| BusinessForbidden[GlobalExceptionHandler : 403]
    CurrentActor -->|propriétaire| Mutation[Modification de l'offre et des tags]
```

Le filtre JWT est celui du resource server Spring Security. Avec un bearer invalide,
son gestionnaire d'échec appelle directement l'entry point : 401 avant MVC, sans passer
par ExceptionTranslationFilter. Sans bearer, le filtre poursuit ; AnonymousAuthenticationFilter
fournit une identité anonyme, AuthorizationFilter refuse, puis ExceptionTranslationFilter
appelle l'entry point : 401. Avec une identité valide mais un rôle insuffisant, le refus
d'AuthorizationFilter remonte à ExceptionTranslationFilter et à l'AccessDeniedHandler : 403.
Si le rôle autorise la route, le contrôleur appelle le service ; une propriété étrangère
lève ForbiddenOperationException, traduite par GlobalExceptionHandler en 403 avant mutation.
Les refus conservent `application/problem+json`, `status`,
`title` et `detail`, avec des messages génériques. Le `SecurityContext` ne repose pas sur
une HttpSession : configuration STATELESS et cache des requêtes désactivé. Les contrôles
en base sur RefreshSession restent nécessaires. La présence de SessionManagementFilter
dans la chaîne ne signifie donc pas que l'identité est conservée dans une HttpSession.
OAuth2ProtectedResourceMetadataFilter sert la métadonnée du resource server et ne valide
pas le JWT métier. Form login, Basic et logout implicite sont
désactivés ; le transport de l'access utilise explicitement Authorization.

## Matrice appliquée dans le code

| Méthode et route | Accès |
|---|---|
| POST inscription, login, refresh, logout ci-dessus | Public ; validation du corps et de la preuve par le service |
| GET `/api/offres`, `/api/offres/{id}` | PUBLISHER, ADVERTISER, ADMIN avec access valide |
| POST `/api/offres` | ADVERTISER ; propriétaire imposé par l'identité |
| PUT `/api/offres/{id}` | ADVERTISER propriétaire seulement |
| POST `/api/offres/{offerId}/campaigns` | ADVERTISER propriétaire de l'offre seulement |
| PATCH `/api/admin/profiles/{id}/status` | ADMIN seulement |
| GET `/api/publishers`, `/api/publishers/{id}` | ADMIN seulement |
| GET `/api/advertisers`, `/api/advertisers/{id}` | ADMIN seulement |
| GET `/api/campaigns?status=...` | ADMIN seulement |
| PATCH `/api/campaigns/{id}/status` | ADVERTISER actif propriétaire seulement, accord explicite du brief affiliate |
| Routes affiliate `/api/v1/...` et `/r/{code}` | Voir la [matrice dédiée](affiliate/endpoints.md) |
| Autres routes | Refus par défaut |

La création d'une campagne vérifie le propriétaire de son offre avant toute écriture.
Le PATCH de statut campagne contrôle l’identité JWT, la propriété dans CampaignService
et le profil actif, puis conserve les transitions métier et publie les événements d’arrêt.
Une route
protégée sans access valide donne 401 ; une identité valide sans le droit requis donne 403.
Le brief officiel ne donne pas de matrice exhaustive route par route. Cette matrice est
le choix local vérifié par les tests ; les droits de campagnes laissés ouverts par
l'utilisateur ne sont pas étendus sans confirmation.

## Contrat de propriété des offres

Le DTO de création conserve son champ `advertiserId` obligatoire et positif pour
compatibilité avec l'API existante. Cette valeur ne choisit jamais le propriétaire.
`OfferService.create` construit les données confiées au mapper avec le `profileId` issu
de l'identité ADVERTISER validée et vérifie que ce profil est actif. La suppression ou le
caractère facultatif du champ serait une évolution de contrat à confirmer : le brief
officiel ne fixe pas la forme du DTO, seulement l'impossibilité d'usurper un propriétaire.

Le PUT attend title, landingUrl et niche, ainsi que description et tags si nécessaires.
Le propriétaire enregistré est immuable par ce DTO. Après lecture de l'offre,
`requireOwnership(offer.getAdvertiserId())` s'exécute avant le mapper, la résolution des
tags et l'enregistrement. ADMIN n'obtient pas de droit implicite d'écriture d'offre.

## Sources des choix

- [Spring Security : resource server JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) pour JwtDecoder et la chaîne d'authentification.
- [Spring Security : autorisation des requêtes](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) pour les règles par méthode/route et le refus par défaut.
- [Spring Security : architecture Servlet](https://docs.spring.io/spring-security/reference/servlet/architecture.html) pour les filtres et le SecurityContext.
- [Spring Security : PasswordEncoder et PBKDF2](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) pour la vérification des mots de passe hachés.
- [Spring Framework : rollback transactionnel](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html) pour l'annulation d'une inscription en échec.
- [Spring Modulith : vérification](https://docs.spring.io/spring-modulith/reference/verification.html) pour les frontières de modules et l'absence de cycle.

Les choix locaux de durée, de refresh opaque et de rotation décrits ici proviennent du
code du dépôt demandé ; ils ne sont pas présentés comme des obligations de ces sources.
