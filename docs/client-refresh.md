# Renouvellement depuis un client de l'API

Périmètre confirmé par l'utilisateur le 6 décembre 2026 : le dépôt livre une API Spring
Boot sans client séparé. Le renouvellement via l'API est testé ; son déclenchement
automatique côté client est documenté ici. Si l'évaluation exige de le voir dans une
interface, cette attente reste à confirmer avec le formateur.

## Contrat serveur existant

Après login200, le JSON contient seulement `accessToken` et `refreshToken`. Conserver la
paire ensemble en mémoire, sans la journaliser ni l'exporter dans une collection. Les
requêtes métier portent `Authorization: Bearer` avec l'access, jamais avec le refresh.

Pour renouveler, envoyer **POST `/api/auth/refresh`**, `Content-Type: application/json`,
avec le champ `refreshToken` contenant la dernière preuve reçue. Ce corps ne contient
ni email ni mot de passe. Ne pas recopier l'en-tête Bearer d'une requête métier : un access
expiré envoyé à une route publique peut être refusé par le filtre avant le contrôleur.

Succès200 : nouvelle paire dans le même format et `Cache-Control: no-store`. Remplacer
**les deux valeurs** avant de poursuivre les requêtes métier : la rotation a révoqué
l'ancienne session, donc son access et son refresh sont devenus inutilisables. Un refresh
inconnu, expiré, révoqué ou déjà consommé donne401 ; une preuve vide donne400. Si le compte
ou le profil n'est plus actif, le serveur refuse le renouvellement.

L'access porte `exp` dans son JWT et dure900 secondes. Le JSON de réponse actuel ne
fournit pas de champ `expiresIn`. Lire `exp` côté client peut aider à planifier un appel
un peu avant l'échéance, mais cette lecture locale ne valide aucune signature ni aucun
droit : les décisions d'authentification restent au serveur.

## Algorithme d'intégration

1. Quand l'utilisateur est actif et que l'access approche de son échéance, demander une
   seule rotation. Un mécanisme « single flight » partage la même promesse de refresh
   entre les appels concurrents et entre onglets si le client partage sa session.
2. Mettre les nouvelles requêtes métier en attente pendant cette rotation ; une rotation
   réussie invalide l'access précédent. Installer atomiquement la paire de remplacement,
   puis reprendre les appels avec le nouvel access.
3. Sur un401 métier, vérifier d'abord si une autre requête vient de remplacer la paire.
   Sinon, tenter au maximum un renouvellement avec la preuve courante. Un401 n'indique
   pas nécessairement une simple expiration : une suspension ou une révocation peut
   imposer un retour à l'écran de connexion.
4. Après renouvellement, rejouer seulement une requête dont le rejeu est sûr. Ne pas
   relancer aveuglément un POST ayant un effet métier ou une requête dont l'issue est
   inconnue. Sur403, conserver le refus d'autorisation et ne pas boucler sur refresh.
5. Si refresh est refusé, effacer la paire locale et proposer une nouvelle connexion.
   En cas d'erreur réseau pendant la rotation, ne pas rejouer en boucle l'ancienne preuve :
   le serveur a pu avoir terminé la rotation sans que la réponse parvienne au client.
6. Au logout, arrêter la planification, attendre ou résoudre un refresh en cours pour
   obtenir la dernière preuve, puis appeler POST `/api/auth/logout` avec celle-ci, sans
   bearer. Après204, effacer les deux valeurs. Un ancien refresh déjà consommé ne permet
   pas de déconnecter sa session de remplacement.

Le stockage durable, le partage entre onglets et la protection du client dépendent de
la plateforme future. Cette documentation n'ajoute ni cookies ni endpoint navigateur
au contrat serveur actuel.

```mermaid
sequenceDiagram
    participant C as Client actif
    participant A as API Spring Boot
    C->>A: login (identifiants, une fois)
    A-->>C: 200 paire initiale, conservée en mémoire
    C->>A: GET offres avec access
    A-->>C: 200
    Note over C: Échéance proche : une demande partagée de refresh
    C->>A: POST refresh (dernière preuve, sans mot de passe ni bearer)
    A-->>C: 200 paire de remplacement
    Note over C: Remplacer les deux valeurs
    C->>A: GET offres avec nouvel access
    A-->>C: 200
    C->>A: Ancienne preuve refresh rejouée pour le test
    A-->>C: 401
```

## Preuves de la démonstration

`SecurityDemoIT` exécute réellement refresh200, GET avec le nouvel access200 et rejeu de
l'ancien refresh401. `AuthenticationRegressionIT` vérifie aussi que l'ancien access401,
que la session de remplacement reste utilisable après rejeu et que deux renouvellements
simultanés ne réussissent pas tous les deux. La politique locale ne révoque pas toute la
famille de sessions lors du rejeu ; ne pas lui attribuer une autre politique de sécurité.

```powershell
mvn '-Dit.test=SecurityDemoIT,AuthenticationRegressionIT' verify
```

Sources de conception : [resource server JWT Spring Security](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html),
[définition du refresh RFC 6749 §1.5](https://www.rfc-editor.org/rfc/rfc6749#section-1.5).
L'algorithme d'intégration ci-dessus est proposé pour le contrat local ; ces références
ne sont pas présentées comme la preuve qu'un client automatique existe dans le dépôt.
