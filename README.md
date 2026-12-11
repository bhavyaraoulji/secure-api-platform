# secure-api-platform

Three small Spring Boot services I put together to work through OAuth 2.0 and OpenID Connect end to end, instead of just reading about it.

- **auth-server** (port 9000) – issues tokens using Spring Authorization Server
- **orders-api** (port 8081) – a REST API that only accepts valid tokens with the right scopes and roles
- **gateway** (port 8080) – Spring Cloud Gateway in front of the API. Checks the token first and rate-limits each caller

Java 21, Spring Boot 3.3.

## What each piece does

**auth-server**
- Two clients: `orders-service` for machine-to-machine calls (client credentials), and `orders-web` for a browser app (authorization code with PKCE required).
- Refresh tokens get rotated every time they're used, so an old one can't be replayed.
- Access tokens are RS256-signed JWTs. Public keys are at `/oauth2/jwks` and OIDC discovery is at `/.well-known/openid-configuration`.
- I added an `aud` claim and a `roles` claim to access tokens so the API can check who the token was meant for and what the caller is allowed to do.

**orders-api**
- Checks the signature, expiry, issuer, and audience on every request. A token issued for some other API gets rejected even if it's signed correctly.
- `GET /orders` needs `orders.read`, `POST /orders` needs `orders.write`, and `DELETE /orders/{id}` needs the `ADMIN` role.
- Anything not on that list is denied by default. I'd rather forget to open something than forget to close it.

**gateway**
- Rejects missing or bad tokens before forwarding anything.
- Rate limit per caller (based on the token's subject). Go over it and you get a 429 with a `Retry-After` header. The default is 20 requests a minute.
- The API still validates the token itself. The gateway is a first check, not the only one.

## Running it

You need Java 21 and Maven.

```bash
mvn verify          # builds everything and runs the tests

# then in three terminals
mvn -pl auth-server spring-boot:run
mvn -pl orders-api spring-boot:run
mvn -pl gateway spring-boot:run
```

Get a token and call the API through the gateway:

```bash
TOKEN=$(curl -s -u orders-service:orders-secret \
  -d grant_type=client_credentials -d "scope=orders.read orders.write" \
  http://localhost:9000/oauth2/token | jq -r .access_token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orders

curl -X POST -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"item":"router","quantity":2}' http://localhost:8080/api/orders
```

## Tests

- **auth-server:** token issued for valid client credentials. Token has the right audience, scopes, roles, and RS256. Wrong secret gets 401, unknown scope gets `invalid_scope`, discovery and JWKS endpoints are up.
- **orders-api:** I sign real tokens in the test and check each way one should fail: expired, wrong audience, wrong issuer, signed by a key the API doesn't trust. Plus the endpoint rules: missing scope, missing role, unlisted paths.
- **gateway:** no token gets 401, going over the limit gets 429, limits are per caller and reset after the window.

GitHub Actions runs `mvn verify` on every push.

## Shortcuts I took on purpose

- Client secrets and demo users are hard-coded with `{noop}` so it's easy to run locally. These would come from a secrets store in a real setup.
- The signing key is generated fresh on startup. That's fine locally, but in production it'd live in a key store so tokens survive restarts.
- The rate limiter keeps counts in memory. With more than one gateway instance it would need Redis or similar.
- Orders are stored in memory.
