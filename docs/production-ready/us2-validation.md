# US2 — Actuator et métriques

L'exposition est limitée à health, info et metrics. Les seules URL publiques sont
les GET health, health/liveness et health/readiness. Toute autre URL Actuator
requiert ADMIN ; les endpoints non exposés restent inaccessibles même pour ADMIN.
Les règles JWT, les rôles applicatifs et les réponses 401/403 sont préservés.

La readiness vérifie la base, la liveness seulement l'état du processus. Les
détails health ne sont jamais publiés. Les informations de build sont générées
par Maven, avec les cinq métadonnées demandées.

Les écritures sont instrumentées après commit via TransactionSynchronization :
clics, nouvelles commissions CPC/CPL/CPA, décisions et pauses automatiques.
Les relectures idempotentes et campagnes déjà arrêtées ne déclenchent pas de
nouvelle incrémentation. Un rollback n'exécute aucun callback de métrique.
Les pauses manuelles ou remplacements de campagne ne font pas partie du compteur
automatique défini par le brief.

Le Timer des postbacks couvre chaque tentative HTTP, incluant authentification,
validation, refus métier, doublon et limite. Il enregistre un seul échantillon,
avec les listes fermées de tags du PDF. Le compteur de limites n'a aucun tag.
Les refus sans raison métier correspondante utilisent AUCUNE.

Tests ajoutés : callbacks commit/rollback, valeurs de tags, une mesure par tentative,
absence de tags libres, endpoints publics/protégés, JWT réels, postbacks concurrents,
rollback réel et rejeu d'une pause. Les tests SMTP utilisent un mock ; leur health
check mail est désactivé uniquement dans les ressources de test.

Commande de validation complète : `mvn -o -ntp clean verify`.
Résultat : 281 tests unitaires et 80 tests d'intégration réussis, aucun échec,
erreur ou test ignoré. BUILD SUCCESS. Rapport chiffré : `us2-results.json`.
La reconstruction propre a supprimé un artefact de test invalide généré dans
le dossier partagé avec l'IDE ; les sources ont été recompilées avec javac.
