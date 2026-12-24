# Local Root CA Setup (`burpdroid_ca.pem`)

BurpDroid generates a dynamic RSA-2048 Root CA certificate locally using **BouncyCastle 1.78.1** on first launch. Per-host leaf certificates with SAN entries are signed on demand when handling HTTPS `CONNECT` tunnels.

## Exporting the CA Certificate
1. Open **Dashboard** in BurpDroid.
2. Locate the **Local Root CA (TLS Intercept)** card.
3. Tap **Export PEM** to share/save `burpdroid_ca.pem`.

## Installing on Android (User Trust Store)
1. Go to **Settings → Security & privacy → More security settings → Encryption & credentials → Install a certificate → CA certificate**.
2. Confirm the warning and select `burpdroid_ca.pem`.
3. Note: Starting with Android 7+, apps only trust user-installed CAs if their `network_security_config.xml` allows `<certificates src="user" />`. Your own debug/QA builds should include this for staging variants only.

## Regenerating the CA
Tap the refresh icon on the **Local Root CA** card to generate a brand-new Root CA keypair and clear the cached leaf certificates. Re-export and reinstall the new `.pem` file on devices you test with.
