# Intellecta
Intellecta is an intelligent study companion that helps students plan, execute, and analyze their study sessions through gamification, analytics, and comprehensive study management features.


## Tests

Both sides run without a database or any environment variables. CI runs the same tests on every pull request.

| Side | Command |
|---|---|
| Backend (Java 21) | `cd intellecta-backend && ./mvnw test` |
| Frontend (Node 22) | `cd intellecta-frontend && npm ci && npm run test:ci` |
