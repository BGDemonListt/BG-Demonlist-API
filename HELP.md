# BGDL API Help

Quick reference for contributors working on the local API.

## Useful commands

```bash
./mvnw spring-boot:run
./mvnw test
./mvnw clean package
```

## Runtime checklist

- Java `21`
- PostgreSQL database reachable through `DB_URL`, `DB_USER`, and `DB_PASSWORD`
- JWT config: `JWT_SECRET`, `JWT_EXPIRATION`, `REFRESH_TOKEN_EXPIRATION`
- Frontend URLs driven by `FRONTEND_URL`
- Mail config: `GMAIL_USERNAME`, `GMAIL_PASSWORD`
- Google OAuth login: `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- Discord account linking: `DISCORD_CLIENT_ID`, `DISCORD_CLIENT_SECRET`

## API behavior cheatsheet

- Base URL: `http://localhost:8080`
- Player pagination size: `15`
- Demon pagination: defaults to `20`; `size=1-100`
- Player and demon pages are 1-based
- New accounts can claim an existing player before submitting. A successful submission creates a player for an unlinked account and is saved as `PENDING`.
- Region assets are served through `/files/regions/flags/*.png`
- Demon list filters: `name`, `tagIds`, `minPosition`, `maxPosition`, `tagMatch=ANY|ALL`; `sort=POSITION|NEWEST`
- Admin list endpoints return `PageResponse`; records/claims support status and search filters
- Own record and claim history is available under `/records/me` and `/player-claims/me`
- Public stats, published events, badge definitions, and demon options are available
- Player list filters: `name`, `region`

## Security and moderation notes

- Local registration enables password sign-in immediately by default. Set `AUTH_REQUIRE_EMAIL_VERIFICATION=true` to restore confirmation emails and the 204 response.
- Google OAuth requires a verified Gmail or Google Workspace email, enables the account, and issues auth cookies.
- Discord OAuth is used only for linking/unlinking an existing authenticated account.
- Admin-only moderation covers demon CRUD, record review, and skillset-tag management through method security.

## Data and schema notes

- The project is configured for PostgreSQL.
- Flyway migrations exist in `src/main/resources/db/migration`.
- Flyway is enabled; Hibernate `ddl-auto=validate` verifies mappings after migration.
- Static uploads are expected under `server/src/main/resources/static/uploads/`.

## Rate limits

- `general_api_rate_limiter`: `3000` requests per `1m`
- `sensitive_operations_rate_limiter`: `100` requests per `1m`
- `moderation_rate_limiter`: `600` requests per `1m`

## Repo docs

- Project overview: `README.md`
- Manual verification flow: `docs/manual-testing.md`
- Postman collection: `docs/postman/BGDL-API.postman_collection.json`
- Contract and rollout notes: `docs/backend-contract.md`
