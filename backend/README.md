# SCCS-16 — Authentication API

Java 21, Spring Boot 3.5.16, modular monolith. The identity module owns accounts and roles. The auth module issues HS256 access tokens and checks revocation and account status on each authenticated request.

## Local development

From backend, run:

~~~powershell
mvn test
mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
~~~

The dev profile uses an in-memory H2 database and seeds student@sccs.test, operator@sccs.test and admin@sccs.test with password SccsDemo123!. These credentials and the fixed signing key are for local development only. Never enable dev in a deployed environment.

## API

| Method | Path | Access |
|---|---|---|
| POST | /api/auth/login | Public, JSON email and password |
| GET | /api/auth/me | Bearer access token |
| POST | /api/auth/logout | Bearer access token, revokes its jti |

Login returns accessToken, tokenType, expiresIn in seconds and role. Invalid credentials and disabled accounts return 401. Invalid, expired or revoked tokens return 401. Invalid request bodies return 400. Logout returns 204. Tokens expire after 900 seconds. The client should discard its token after logout or 401.

Import docs/SCCS-16-auth.postman_collection.json into Postman. Run the collection against the dev profile. The login request stores the token in a collection variable. Clear that variable when finished.

## Database and deployment

The default profile expects MySQL 8.4 and Flyway migrations. Configure SCCS_DB_URL, SCCS_DB_USER, SCCS_DB_PASSWORD and SCCS_JWT_SECRET. The secret must be at least 32 random bytes and kept outside Git. Set SCCS_FRONTEND_ORIGIN to the allowed frontend origin. Use HTTPS in deployed environments.

The default schema is created by V1__identity_and_revoked_tokens.sql. Existing databases need a reviewed migration plan. Account registration and password management are owned by ST-01. Role enforcement is coordinated with ST-03. This implementation provides access tokens without refresh tokens. Revoked token rows should be periodically purged after expiry. Add login rate limiting and monitoring before public deployment.

## Verification

The automated tests use H2 and exercise login, roles, invalid credentials, bearer access and logout. Run the Postman collection for HTTP verification against a running server. MySQL integration requires a separate environment test.

## Auth package structure

~~~text
vn.sccs.auth
  control/  REST endpoints
  model/    validated request DTOs
  view/     response DTOs
  entity/   JPA entities for revoked tokens
  repo/     Spring Data JPA repositories
  service/  login and logout business logic
  config/   JWT, security and CORS configuration
~~~

Account persistence remains in the identity module. Both Account and RevokedToken use JPA entities and JpaRepository. The view package contains JSON response DTOs for the REST API.