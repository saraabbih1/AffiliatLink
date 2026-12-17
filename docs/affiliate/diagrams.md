# Diagrammes de l’intégration affiliate

## Dépendances de modules

```mermaid
flowchart LR
    affiliate -->|CurrentActor, BudgetEpuise| common
    affiliate -->|ProfileApi| profile
    affiliate -->|CampaignApi, CampaignStopped| offer
    offer -->|ProfileApi, ProfileSuspended| profile
    offer --> common
    profile -->|AuthAccountService, LoginProfileStatus| auth
    profile --> common
    auth -->|CurrentActor| common
```

Les flèches sont les dépendances de code, vérifiées par ApplicationModules.verify().
Le contrat LoginProfileStatus appartient à auth et est implémenté dans profile : auth
n’importe donc pas profile. affiliate ne lit ni entité ni repository de profile/offer/auth.
Les contrats à la racine de chaque module sont publics dans Spring Modulith ; les
sous-packages restent internes.

## Classes et associations

```mermaid
classDiagram
    class Profile {
        Long id
        ProfileStatus status
    }
    class Publisher
    class Advertiser
    Profile <|-- Publisher
    Profile <|-- Advertiser
    class AuthAccount {
        Long id
        Long profileId
        Role role
        String passwordHash
    }
    class RefreshSession {
        Long id
        Long accountId
        String tokenHash
        Instant expiresAt
    }
    AuthAccount "1" .. "0..*" RefreshSession : accountId
    AuthAccount .. Profile : profileId
    class Offer {
        Long id
        Long advertiserId
        String landingUrl
    }
    class Campaign {
        Long id
        BigDecimal budget
        PayoutModel payoutModel
        BigDecimal payoutValue
        CampaignStatus status
    }
    Offer "1" --> "0..*" Campaign
    Offer .. Advertiser : advertiserId
    class Participation {
        Long id
        Long publisherId
        Long campaignId
        String code
        boolean active
    }
    Participation .. Publisher : publisherId
    Participation .. Campaign : campaignId
    class Click {
        UUID id
        String ipHash
        boolean billable
        Instant createdAt
    }
    Participation "1" <-- "0..*" Click
    class Conversion {
        Long id
        Long advertiserId
        String orderId
        ConversionType type
        BigDecimal saleAmount
    }
    Click "1" <-- "0..*" Conversion
    class Commission {
        Long id
        BigDecimal amount
        CommissionStatus status
        String rejectionReason
        Instant decidedAt
        approve(Instant)
        reject(String, Instant)
    }
    Click "1" <-- "0..*" Commission
    Conversion "0..1" <-- "0..1" Commission
```

Les pointillés entre modules sont des identifiants scalaires, sans association JPA.
La base garantit néanmoins l’existence du publisher et de la campagne. Dans affiliate,
chaque commission a un clic ; la conversion est absente pour le CPC. Un index unique
partiel empêche deux commissions CPC pour un même clic ; une contrainte unique lie
chaque conversion à une seule commission.

## Postback transactionnel

```mermaid
sequenceDiagram
    participant Client as Advertiser
    participant Security as JWT + session
    participant Limit as Rate limiter
    participant API as ConversionService
    participant TX as ConversionRegistrationService
    participant Offer as CampaignApi
    participant DB as PostgreSQL
    Client->>Security: POST postback avec Bearer
    Security->>Limit: Identité authentifiée ADVERTISER
    alt quota dépassé
        Limit-->>Client: 429 ProblemDetail + Retry-After
    else quota disponible
        Limit->>API: Corps validé
        API->>TX: Transaction REQUIRES_NEW
        TX->>DB: Chercher advertiserId + orderId
        alt déclaration déjà reçue
            TX-->>Client: 200 conversion existante
        else nouvelle déclaration
            TX->>DB: Clic, âge et participation
            TX->>Offer: Propriété, compatibilité et verrou campagne
            Offer->>DB: SELECT FOR UPDATE et rechargement
            TX->>DB: Somme des commissions non refusées
            alt montant supérieur au disponible
                TX-->>Client: 409, rollback
            else budget suffisant
                TX->>DB: Conversion + commission EN_ATTENTE
                TX->>TX: Publier BudgetEpuise si nécessaire
                TX-->>Client: 201 après commit
            end
        end
    end
```

Une collision d’unicité simultanée annule la transaction perdante. ConversionService,
qui n’est pas transactionnel, relit alors la conversion après le rollback et répond 200.

## Événements durables

```mermaid
sequenceDiagram
    participant Profile as profile
    participant Offer as offer
    participant Affiliate as affiliate
    participant Registry as Registre Modulith
    Profile-->>Registry: ProfileSuspended (commit)
    Registry-->>Offer: Listener asynchrone
    Offer->>Offer: Campagnes actives vers PAUSED
    Offer-->>Registry: CampaignStopped (commit)
    Registry-->>Affiliate: Listener asynchrone
    Affiliate->>Affiliate: Participations inactive, historique conservé
    Affiliate-->>Registry: BudgetEpuise (commit)
    Registry-->>Offer: Listener asynchrone
    Offer->>Offer: Campagne vers PAUSED
    Offer-->>Registry: CampaignStopped
    Registry-->>Affiliate: Désactiver les participations
```

L’état se propage après commit. Le chemin synchrone de dépense vérifie aussi le statut
advertiser/campagne et le budget sous verrou : la sécurité financière ne dépend pas de
la vitesse de livraison du listener. Les événements en attente sont republiés au redémarrage
selon la configuration Modulith déjà présente dans le projet.
