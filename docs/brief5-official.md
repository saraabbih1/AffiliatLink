# Brief 5 — référence de cette livraison

Source : texte officiel transmis par l'utilisateur dans cette session le 6 décembre 2026,
pour `saraabbih1/AffiliatLink`. Cette synthèse conserve les exigences ; elle ne remplace
pas le texte pédagogique original ni une validation de l'évaluateur.

## Besoin du client

Les modules profile et offer existent. Il faut empêcher une campagne publiée au nom
d'une autre marque en changeant un identifiant, ainsi que la suspension publique d'un
compte. Chaque utilisateur s'authentifie, les droits dépendent du rôle et un advertiser
ne touche qu'à ses propres offres. Une connexion expire rapidement et doit se prolonger
automatiquement pendant l'utilisation, sans ressaisie permanente du mot de passe.

## Exigences vérifiables

1. User stories et critères d'acceptation pour inscription, connexion, renouvellement,
   déconnexion, autorisation par rôle et propriété des données.
2. Diagramme de classes intégrant la sécurité au modèle existant.
3. Authentification JWT : access de courte durée, refresh permettant son renouvellement,
   refus des refresh expirés ou révoqués. Mot de passe haché, jamais stocké ni renvoyé en
   clair ; compte non actif sans token ; routes protégées sans access valide refusées.
4. Autorisations advertiser/publisher/administrateur et propriété vérifiées par tests.
5. Schéma exact des filtres, emplacement du filtre JWT, explication du trajet d'une
   requête autorisée et des refus 401/403 sans support.
6. Tests unitaires de l'inscription, du login, de l'émission/validation des tokens et
   des règles d'autorisation, avec exceptions.
7. Respect Spring Modulith, même format d'erreur que le reste de l'API, absence de
   secrets dans le repository et de données personnelles dans les logs (contrainte 09-08).
8. CT3N2 : chaque bug reformulé avant correction, avec attendu, obtenu, reproduction.
   CT4N2 : sources des décisions citées dans README et PR. CT6N3 : présentation et
   démonstration structurées dans le temps imparti.

Organisation individuelle sur cinq jours : documentation/conception, inscription/login,
filtre/refresh, autorisations/tests, finalisation/chaîne/README.

## Livrables et évaluation

User stories avec critères dans Jira, diagramme, dépôt avec branche et PR par story,
README sourcé expliquant configuration et API, démonstration de l'application sécurisée.
L'évaluation prévoit 5 min de présentation, 10 min de démonstration, 10 min d'entretien
technique et 10 min de code review/mise en situation.

## Précisions explicites de l'utilisateur

- Priorité au POST de campagne sur sa propre offre : succès ; autre advertiser : 403,
  aucune insertion. Tester avant intégration dans develop.
- Les permissions de modification et de changement de statut des campagnes attendent
  confirmation ; ne pas les inventer à partir de tickets d'un autre dépôt.
- Conserver le modèle de sessions local ; les tickets Bouchraelqartit/AffiliateLink
  apportent seulement du contexte.
- Jira : lecture et propositions de correction dans le dépôt ; aucune écriture Jira.
- Une branche/PR par ajout, intégration develop avant le suivant, puis clean verify final.
- Ne pas modifier main, les changements locaux, les stashes ou le Google Sheet.
- Suivi manuel : « Propriété des offres → Terminé », « Vérification finale → En cours »
  jusqu'au résultat de la revue.

Le brief ne prescrit ni BCrypt, ni UUID pour les sessions, ni refresh JWT obligatoire,
ni durées 5/30 minutes, ni matrice exhaustive de routes. Ces choix doivent être défendus
à partir du code réellement livré, sans importer le modèle d'un autre apprenant.
