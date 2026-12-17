# Comprendre et défendre le module affiliate

## Le parcours métier

Un publisher rejoint une campagne active. La participation contient son identifiant,
celui de la campagne et un code UUID. Un visiteur ouvre `/r/{code}` : le serveur conserve
un clic avec un nouvel UUID, puis transmet cet identifiant dans `aff_click_id` à la page
de l’offre. L’advertiser peut ensuite déclarer une vente/inscription avec ce clickId et
son propre numéro de commande. La commission est calculée, réservée au budget et créée
EN_ATTENTE dans la même transaction. L’advertiser propriétaire décide de la valider ou
de la refuser ; le refus conserve l’historique et libère le montant engagé.

## Classes et responsabilités

| Classe ou famille | Responsabilité | Pourquoi cette séparation |
|---|---|---|
| Participation, Click, Conversion, Commission | État du domaine et invariants locaux : code, hash, montants, transitions terminales | Les règles d’un objet ne dépendent pas du contrôleur HTTP |
| Enums ConversionType/CommissionStatus | États et valeurs permis | Pas de chaînes libres dans les règles métier |
| DTO request/response | Contrats JSON, validation d’entrée et données retournées | Aucune entité JPA exposée par les contrôleurs |
| Mappers MapStruct | Transformer les entités en réponses | Mappings vérifiés à la compilation, sans requêtes métier dans les DTO |
| ParticipationService | Éligibilité du publisher issu du JWT, campagne active et unicité | Un cas d’usage par service |
| TrackingService | Déduplication, enregistrement, commission CPC et URL finale | La transaction couvre clic et éventuelle commission |
| IpHasher | HMAC-SHA256 de l’IP avec un secret extérieur au dépôt | Une IP n’est pas protégée par un simple hash sans secret : son espace de recherche est petit |
| ConversionService | Identité advertiser et récupération d’un doublon concurrent après rollback | La récupération doit s’exécuter hors de la transaction annulée |
| ConversionRegistrationService | Idempotence, clic, propriétaire, âge, modèle, budget et insertion | Une transaction unique pour le travail d’écriture |
| BudgetService/BudgetReservation | Calcul du montant et contrôle du disponible sous verrou | Même règle pour CPC, CPL et CPA |
| CommissionDecisionService | Propriété, verrou campagne puis commission et décision finale | Évite le double remboursement et les décisions contradictoires |
| PerformanceService | Agrégations paginées et isolées par utilisateur | Les clics/conversions/commissions sont agrégés séparément pour éviter leur multiplication par jointures |
| Repositories et projections statistiques | Persistance, verrous et agrégations SQL/JPQL | Pas de calcul de tableaux de bord en chargeant tout l’historique en mémoire |
| CampaignApi et CampaignQueryService (offer) | Vue publique de campagne et acquisition du verrou financier | affiliate n’importe pas Campaign ou CampaignRepository |
| CurrentActor et SecurityCurrentActor | Identité de confiance depuis le JWT validé | Un identifiant transmis par le client n’est jamais une preuve de propriété |
| PendingPublisherParticipationAccess | Exception PENDING sur un seul POST, autorisée par l’utilisatrice | Les autres routes et le refresh conservent le contrôle de statut actif |
| PostbackRateLimiter/intercepteur/advice | Quota atomique par advertiser, vérifié avant traitement, réponse 429 | Une marque ne consomme pas le quota d’une autre |
| BudgetEpuise, CampaignStopped et listeners | Communication asynchrone durable entre modules | Aucun cycle de dépendance entre affiliate et offer |

## Ce que garantit une transaction

Si l’insertion d’une conversion ou de sa commission échoue, la transaction revient à
son état initial. Il ne reste pas de conversion sans commission ni de clic CPC facturé
sans budget. Le verrou PostgreSQL `SELECT ... FOR UPDATE` est conservé jusqu’au commit
ou au rollback : le calcul du budget et les décisions de commissions d’une même
campagne se font ainsi dans un ordre unique, même avec plusieurs threads HTTP.

Le disponible est `budget total - somme(EN_ATTENTE + VALIDEE)`. REFUSEE n’entre pas dans
la somme. Il n’y a pas de colonne « disponible » à maintenir en parallèle : changer le
statut sous le même verrou suffit à restituer l’argent. La campagne est rechargée sous
verrou pour éviter un ancien état conservé dans le cache de premier niveau JPA.

## Pourquoi BigDecimal

`double` représente les décimales en binaire et peut introduire une approximation.
Les montants sont donc des BigDecimal construits depuis des chaînes décimales ou JSON.
Pour CPA_PERCENT : `saleAmount × payoutValue / 100`, avec deux décimales et HALF_UP.
Exemple : 123,45 × 10 % = 12,345, arrondi à 12,35 MAD. Le modèle principal autorise 0 % ;
une commission arrondie à zéro est donc valide. CPC, CPL et CPA_FIXED exigent une
valeur strictement positive.

## Idempotence et concurrence

Le numéro de commande est unique **par advertiser**. Une répétition rend la conversion
existante avec HTTP 200, avant les contrôles d’âge ou de budget. Deux requêtes peuvent
voir initialement « aucune conversion » ; la contrainte unique PostgreSQL garantit
néanmoins une seule insertion. La requête perdante annule sa transaction et relit le
résultat validé par l’autre requête. Un vrai budget insuffisant reste un 409.

Les clics répétés ne disparaissent pas : ils ont chacun un UUID, mais seul le premier
clic d’une même IP hachée et d’un même lien dans les dix minutes est facturable. Le
verrou campagne puis participation protège aussi ce calcul contre deux visiteurs
simultanés. À exactement dix minutes, un nouveau clic devient facturable ; à exactement
trente jours, un clic reste attribuable à une conversion.

## Sécurité à expliquer au formateur

Spring Security valide la signature, l’expiration, l’émetteur, l’audience et l’usage du
JWT. Le validateur de session vérifie ensuite le compte, son rôle/profileId et la session
refresh liée au claim sid. CurrentActor retourne le profileId de ce contexte, puis le
service vérifie la propriété de la campagne. Les règles par rôle et les contrôles de
propriété sont complémentaires.

L’exception PENDING a été explicitement autorisée : un publisher PENDING peut se
connecter, mais son JWT n’est accepté que pour POST participation, qui renvoie 409 via
la règle métier. Aucun accès normal ni refresh n’est accordé avant activation. Un
profil SUSPENDED ou un compte désactivé n’entre jamais dans cette exception. Le format
des JWT, leur signature, leur durée et le modèle des refresh sessions sont conservés.

## Événements et frontières Modulith

BudgetEpuise appartient à common. affiliate le publie et offer l’écoute sans importer
affiliate. offer publie CampaignStopped, que affiliate écoute pour désactiver les
participations. La suspension profile déclenche d’abord la pause dans offer. Les
listeners `@ApplicationModuleListener` travaillent après commit dans leur propre
transaction et s’appuient sur le registre durable Modulith existant.

Un événement est une notification après un changement validé, pas le verrou du budget.
Même pendant le délai asynchrone, le chemin de dépense vérifie l’état et le montant sous
verrou. Les tests attendent la propagation avec Awaitility, sans temporisation arbitraire.

## Comment lire les tests

Les tests unitaires JUnit/Mockito isolent les règles et les refus ; Arrange prépare,
Act exécute le cas d’usage et Assert vérifie le résultat et les interactions. Les tests
IT utilisent PostgreSQL Testcontainers et de vrais JWT pour vérifier le comportement
HTTP, les contraintes Flyway et la concurrence. Les horloges contrôlables permettent
de tester les minutes et les trente jours sans attendre réellement.

Pour une question du formateur, partir d’un scénario du PDF, ouvrir le test correspondant
dans la matrice d’acceptation, puis suivre contrôleur → service → API publique → verrou
ou événement. Montrer ensuite le résultat PostgreSQL et le rapport du build.
