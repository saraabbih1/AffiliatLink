# US1 — validation du 22 décembre 2026

Revue : configuration métier validée, profils dev/test/prod, secrets externes,
logs JSON structurés sans corps de requête, IP, email, commande ni secret.
Tests de confidentialité spécifiques aux postbacks inclus.

La validation complète est exécutée avec `mvn -q verify` (sortie locale ignorée :
`logs/us1-verify.log`). Les avertissements de validation de propriétés et les erreurs
simulées dans les tests sont attendus ; seuls les rapports XML déterminent le résultat.

Résultat de cette session : 276 tests unitaires et 77 tests d'intégration réussis,
zéro échec, zéro erreur, zéro ignoré ; commande terminée avec code 0.

La preuve Postman préexistante, fournie avec le projet et vérifiée :
`logs/postman-live/2f65c2c39915/safe-result.json` : 65 requêtes et 76 assertions,
zéro échec, PostgreSQL 17 et SMTP isolés. Ce rapport est antérieur à cette session.
Grafana OTEL-LGTM 0.44.0 est healthy. L'export effectif de télémétrie relève d'US3.

La stack préserve PostgreSQL et ses volumes. Aucun déploiement cloud.

Inventaire : `AffiliateProperties` porte attributionWindow=30d, dedupWindow=10m
et postback.maxPerMinute=60. `ConversionRegistrationService`, `TrackingService`
et `PostbackRateLimiter` consomment ces valeurs. Les points d'instrumentation
sont TrackingService (clic/CPC), ConversionService/ConversionRegistrationService
(postback/commission), CommissionDecisionService et CampaignService (pauses).

Si un ancien secret versionné a été réellement utilisé, l'opérateur doit le
révoquer et le remplacer avant la production, puis mettre à jour l'environnement.
Cette session ne change aucun ancien secret, conformément à la demande ; elle
ne réécrit pas l'historique Git. Les valeurs des secrets ne figurent dans aucune preuve.
