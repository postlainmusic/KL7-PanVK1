# POSTLAIN TESTING

Engineering Standard 2.0 — mandatory within scope.

Before commit run available compiler, lint, unit and relevant integration checks on the exact candidate. Include negative, boundary and regression cases. Tests must assert behavior rather than merely source presence. If compiler access is unavailable record NOT RUN and reason; existing CI must pass before publication. Never disable a failing test to obtain green status. Physical KL7 tests remain separate.
