# API affiliate

Base locale : `http://localhost:8081`. JSON : `Content-Type: application/json`.
Les routes protégées attendent `Authorization: Bearer <accessToken>`.
L’identité vient du JWT ; aucune route `me` ne prend de publisherId ou advertiserId.

| Méthode et route | Accès | Succès | Refus principaux |
|---|---|---|---|
| POST /api/v1/campaigns/{id}/participations | Publisher ACTIVE ; exception PENDING limitée | 201 participation/lien | 401 JWT invalide/suspendu ; 403 autre rôle ; 404 campagne absente ; 409 PENDING, campagne inactive ou doublon |
| GET /r/{code} | Public, sans Bearer | 302 + Location avec aff_click_id | 404 lien inconnu/inactif, campagne inactive ou clic CPC impossible à financer |
| POST /api/v1/postbacks | Advertiser actif propriétaire | 201 nouveau ; 200 répétition | 400 JSON/montant ; 401 JWT ; 403 rôle/propriétaire ; 404 clic ; 409 âge/modèle/budget ; 429 quota |
| PATCH /api/v1/commissions/{id} | Advertiser propriétaire | 200 commission décidée | 400 décision/motif ; 401/403 ; 404 commission ; 409 état terminal |
| PATCH /api/v1/commissions/{id}/validate | Même règle, corps absent | 200 | Mêmes refus |
| PATCH /api/v1/commissions/{id}/reject | Même règle, corps reason | 200 | Mêmes refus |
| GET /api/v1/publishers/me/performances | Publisher actif | 200 page de participations et métriques | 400 pagination ; 401/403 |
| GET /api/v1/publishers/me/commissions | Publisher actif | 200 historique paginé | 400 pagination/statut ; 401/403 |
| GET /api/v1/advertisers/me/performances | Advertiser actif | 200 page de ses campagnes | 400 pagination ; 401/403 |
| GET /api/v1/advertisers/me/campaigns/{id}/performances | Advertiser propriétaire | 200 métriques et budget | 401/403 ; 404 campagne |
| GET /api/v1/advertisers/me/campaigns/{id}/commissions | Advertiser propriétaire | 200 historique paginé | 400 pagination/statut ; 401/403 ; 404 campagne |
| PATCH /api/campaigns/{id}/status | Advertiser actif propriétaire, selon accord utilisateur | 204 | 400 statut ; 401 JWT ; 403 rôle/propriétaire ; 404 campagne ; 409 transition interdite |

## Corps de requêtes

Participation et redirection : aucun corps.

Postback CPA_FIXED :

```json
{"clickId":"11111111-1111-4111-8111-111111111111","orderId":"CMD-1001","type":"SALE"}
```

CPL : `type: "SIGNUP"`, sans saleAmount. CPA_PERCENT : `type: "SALE"` et
`"saleAmount": 123.45` obligatoire. CPC ne reçoit pas de postback : le clic facturable
crée la commission. orderId est non vide, limité à 100 caractères et normalisé par
suppression des espaces de début/fin. saleAmount est positif, avec au plus deux décimales.
Une même clé advertiser/orderId rend la conversion déjà enregistrée.

Décision conforme au diagramme du brief :

```json
{"decision":"VALIDER"}
```

```json
{"decision":"REFUSER","motif":"commande annulée"}
```

L’alias `/reject` attend `{"reason":"commande annulée"}`. Le motif est obligatoire,
non blanc et limité à 500 caractères. Une décision terminale ne se modifie plus.

Statut campagne : `{"status":"ACTIVE"}`, `PAUSED` ou `ENDED`, selon les transitions
déjà définies dans offer. DRAFT → ACTIVE ; ACTIVE → PAUSED/ENDED ; PAUSED → ACTIVE/ENDED ;
ENDED est terminal. L’activation d’une campagne met l’ancienne campagne active de son
offre en pause.

## Pagination, gains et budget

Les listes affiliate acceptent `page=0&size=10`, page ≥ 0, taille 1 à 100, tri stable
par id croissant. L’historique accepte `status=EN_ATTENTE`, `VALIDEE` ou `REFUSEE` en
filtre facultatif. Le champ `content` contient la page et `totalElements` sa taille totale.

Les métriques exposent totalClicks, billableClicks, nonBillableClicks, conversions,
pendingEarnings, validatedEarnings et rejectedAmount. Les refus restent visibles avec
leur motif, mais ne sont pas des gains. Le budget engagé est attente + validé ; le
disponible est le budget total moins cet engagé.

## Erreurs et quota

Les erreurs métier utilisent le ProblemDetail central du projet. Le quota est vérifié
avant validation du corps et avant le service postback. Une 429 a un Content-Type
`application/problem+json`, un `Retry-After` entier exprimé en secondes, un champ
`status: 429` et une instance égale au chemin demandé. Une requête refusée par quota
ne crée aucune conversion ni commission. Le quota est par advertiser et par minute,
local à l’instance de ce monolithe.

Le JWT PENDING n’est accepté que pour POST participation ; ailleurs il reçoit 401.
Le refresh reste 401 tant que le publisher est PENDING. Après activation, le JWT lié
à une session encore valide reçoit les permissions normales du rôle publisher.
