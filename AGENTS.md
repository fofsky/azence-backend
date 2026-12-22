# AGENTS.md

## Injection du client Envoy

Ne jamais déclarer un bean Spring `Optional<EnvoyMailClient>` pour l’injecter dans `TemplateEmailDispatcher`. Spring injecte alors `Optional.empty`, et le backend part en SMTP même si Envoy est configuré.

Déclarer directement un bean `EnvoyMailClient`. Garder `configured()` comme décision d’usage. Garder un test de contexte Spring (`NotifyConfigurationTest`).

## Vérification après déploiement

1. Le log doit contenir `Envoy <slug> queued`.
2. La ligne `notification.deliveries` doit avoir le slug, la version et `envoy_message_id`.
3. Le webhook Envoy doit ensuite confirmer la livraison.
