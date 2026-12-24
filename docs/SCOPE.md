# Target Scope Enforcement

Scope enforcement is a **core safety guarantee** of BurpDroid.

## Evaluation Rules (`ScopeEngine.evaluate`)
1. **Default-Deny:** If there are zero enabled `Include` rules, every URL evaluates to `OUT OF SCOPE`.
2. **Exclude Always Wins:** Enabled `Exclude` rules are checked first. If any matches, the URL is refused even if an `Include` rule also matches.
3. **Supported Pattern Syntax:**
   - Exact host: `127.0.0.1`, `localhost`, `api.lab.local`
   - Wildcard subdomain: `*.lab.local`
   - Host with port: `127.0.0.1:8080`
   - URL prefix / wildcard path: `https://lab.local/api/*`
   - Regular expression: prefix with `re:`, e.g. `re:^https://.*\\.staging\\.local`

## Active Tools Protected
- **Repeater (`HttpReplayEngine.send`)**: Checks scope before constructing the OkHttp call. Refuses with `OUT OF SCOPE` banner and logs `BLOCKED` to `audit_logs`.
- **Intruder (`IntruderEngine.start`)**: Validates target URL template before launching any worker coroutine. Also re-validates every generated request inside `HttpReplayEngine`.
- **Intercept (optional)**: Toggle `In-Scope` filter in Intercept tab to pause only in-scope traffic.
