# WhatsApp setup

## Integration choice

`go.mau.fi/whatsmeow` (MPL-2.0), the actively maintained open-source Go library for WhatsApp's multidevice Web protocol. It uses a WebSocket and Noise encryption — no headless browser, far lower RAM than `whatsapp-web.js`. The repository's production image builds with `-tags whatsapp_whatsmeow`; the default local build uses a mock transport so tests never connect to WhatsApp.

Alternatives considered: Baileys (TypeScript, Node runtime), whatsapp-web.js (bundles Chromium, high RAM), WAHA/Evolution (extra REST services). None fit the "single lightweight Go binary" requirement as well.

## Limitations and account risk — read before pairing

- This is an **unofficial** client. It is not affiliated with, authorised by or endorsed by WhatsApp/Meta.
- Linking an account to an unofficial client may violate WhatsApp's Terms of Service and can lead to temporary or permanent restriction or ban of the number. The library cannot guarantee you will not be blocked.
- A companion device session can be logged out if the primary phone is unused for about 14 days, or when WhatsApp changes its protocol. Re-pairing may be required.
- Use a dedicated number if you cannot accept the risk to your primary number.
- Only text queries/replies are implemented. No media, groups by default, calls, broadcast lists or status updates.

## First-time QR pairing

1. Set `OPS_ALLOWED_NUMBERS` to your number in digits (e.g. `15550102030`). The process refuses to start with an empty allowlist.
2. Start the assistant with an empty/next state volume. It will detect no stored device.
3. The assistant writes the QR payload to `OPS_PAIRING_QR_PATH` (default `/app/state/pairing-qr.txt`) with mode `0600`. It logs only a generic notice — it never prints the QR payload or session keys.
4. Render the file **locally** into a QR image, for example with `qrencode` on your own machine, or use a trusted local tool. Do not paste the payload into public QR websites.
5. On the phone: WhatsApp → Settings → Linked Devices → Link a Device, then scan the QR.
6. On the `success` event the payload file is deleted. The session database is stored in `OPS_STATE_DIR/whatsapp.db` (SQLite, mode 0600, volume-private).
7. Send a short test message such as `server status` from the allowlisted number.

Headless alternative: whatsmeow also supports a pairing code, but this project ships the QR flow as documented. Adding the pairing-code flow is a future, explicitly reviewed change.

## Reconnection behaviour

- whatsmeow maintains keepalive and automatic reconnection internally.
- Disconnections and connection failures are logged generically without tokens.
- If the session is logged out from the phone, the process stops and requires a fresh pairing; it does not create a new session silently.
- No unsolicited messages are ever sent. The only outbound messages are replies to allowlisted inbound messages.

## Operational notes

- Do not commit the state volume, pairing file or `.env`.
- Restrict the captures/state volumes to the assistant container; never share them with other services.
- Consider a separate WhatsApp number dedicated to this tool so account risk is isolated.
